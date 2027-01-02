package io.github.sonofvader12.consolecrafting.tabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.sonofvader12.consolecrafting.craft.CraftPlanner;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.FireworkRocketRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TabResolverTest {
	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void everyRecipeForAnItemBecomesAVariantInEntryOrder() {
		ResolvedTabs tabs = resolve(List.of(tab("t", 1, List.of("torch", "stick", "torch"))),
				recipe("minecraft:stick_b", Items.STICK), recipe("minecraft:stick_a", Items.STICK), recipe("other:torch", Items.TORCH));

		assertEquals(List.of("t: other:torch minecraft:stick_a minecraft:stick_b"), describe(tabs));
	}

	@Test
	void tabsAreOrderedByOrderThenIdWithAutomaticOnesLast() {
		ResolvedTabs tabs = resolve(
				List.of(tab("b", 5, List.of("stick")), tab("c", -1, List.of("stick")), tab("a", 5, List.of("stick"))),
				recipe("minecraft:stick", Items.STICK), recipe("zoo:torch", Items.TORCH), recipe("farm:chest", Items.CHEST));

		assertEquals(List.of("c", "a", "b", "auto:farm", "auto:zoo"), tabs.tabs().stream().map(ResolvedTabs.Tab::id).toList());
		assertEquals("Mod farm", tabs.tabs().get(3).name());
		assertTrue(tabs.tabs().get(3).automatic());
		assertEquals(Items.CHEST, tabs.tabs().get(3).icon().getItem());
	}

	@Test
	void unlistedRecipesGetOneSlotPerItemInTheTabOfTheirNamespace() {
		ResolvedTabs tabs = resolve(List.of(),
				recipe("minecraft:stick", Items.STICK), recipe("minecraft:stick_2", Items.STICK),
				recipe("minecraft:chest", Items.CHEST), recipe("mod:stick", Items.STICK));

		assertEquals(List.of("auto:minecraft: minecraft:chest | minecraft:stick minecraft:stick_2", "auto:mod: mod:stick"), describe(tabs));
	}

	@Test
	void unknownItemsAreSkippedAndTheTabIconFallsBack() {
		TabDefinition tab = new TabDefinition("t", "T", ResourceLocation.parse("absent:icon"), 1,
				List.of(ids("absent:one"), ids("absent:two", "stick"), ids("diamond"), List.of()));

		ResolvedTabs tabs = resolve(List.of(tab), recipe("minecraft:stick", Items.STICK));

		assertEquals(List.of("t: minecraft:stick"), describe(tabs));
		assertEquals(Items.STICK, tabs.tabs().getFirst().icon().getItem());
	}

	@Test
	void hidingATabMovesItsRecipesToTheAutomaticTab() {
		TabLayout server = new TabLayout(List.of(tab("t", 1, List.of("stick"))));

		ResolvedTabs tabs = resolve(server.overriddenBy(List.of(tab("t", 1))).tabs(), recipe("minecraft:stick", Items.STICK));

		assertEquals(List.of("auto:minecraft: minecraft:stick"), describe(tabs));
	}

	@Test
	void specialRecipesAndEmptyResultsAreLeftOut() {
		ResolvedTabs tabs = resolve(List.of(tab("t", 1, List.of("firework_rocket"))),
				new RecipeHolder<>(ResourceLocation.parse("firework_rocket"), new FireworkRocketRecipe(CraftingBookCategory.MISC)),
				recipe("mod:nothing", Items.AIR));

		assertEquals(ResolvedTabs.EMPTY, tabs);
	}

	@Test
	void anItemMayBeInSeveralTabsButItsRecipesCountOnce() {
		ResolvedTabs tabs = resolve(List.of(tab("a", 1, List.of("stick")), tab("b", 2, List.of("stick"))), recipe("minecraft:stick", Items.STICK));

		assertEquals(List.of("a: minecraft:stick", "b: minecraft:stick"), describe(tabs));
		assertEquals("2 configured tabs with 1 recipes, 0 automatic tabs with 0 recipes", tabs.summary());
	}

	@Test
	void recipesOnlyInFavoritesKeepTheirPlaceInTheAutomaticTab() {
		ResolvedTabs tabs = resolve(List.of(tab("my_favorites", 1, List.of("stick"), List.of("chest")), tab("t", 2, List.of("chest"))),
				recipe("minecraft:stick", Items.STICK), recipe("minecraft:chest", Items.CHEST));

		assertEquals(List.of("my_favorites: minecraft:stick | minecraft:chest", "t: minecraft:chest", "auto:minecraft: minecraft:stick"), describe(tabs));
		assertEquals(ResourceLocation.parse("stick"), tabs.tabs().getFirst().slots().getFirst().variants().getFirst().itemId());
	}

	/** The editor counts slots as the crafting screen does, so the two must leave out the same ones. */
	@Test
	void draftsCountSlotsInTheSameWay() {
		List<RecipeHolder<CraftingRecipe>> recipes = List.of(recipe("minecraft:stick", Items.STICK), recipe("a:chest", Items.CHEST), recipe("b:chest", Items.CHEST));
		Set<ResourceLocation> craftable = TabResolver.craftableItems(recipes, RegistryAccess.EMPTY);
		TabLayout layout = new TabLayout(List.of(tab("t", 1, List.of("absent:x"), List.of("diamond", "stick", "stick"), List.of(), List.of("torch"), List.of("chest"))));
		TabDraft draft = new TabDraft(layout, TabFolder.read(Path.of("absent")), craftable::contains);

		ResolvedTabs.Tab shown = TabResolver.resolve(draft.layout(), recipes, RegistryAccess.EMPTY, name -> name).tabs().getFirst();

		assertEquals(Set.of(ResourceLocation.parse("stick"), ResourceLocation.parse("chest")), craftable);
		assertEquals(shown.slots().stream().map(slot -> slot.variants().stream().map(ResolvedTabs.Variant::itemId).distinct().toList()).toList(),
				draft.slots("t"));
	}

	/** Cobblemon is not loaded in unit tests, so its built-in tabs must disappear without trace. */
	@Test
	void builtInTabsWorkWithoutCobblemon() {
		HolderLookup.Provider registries = VanillaRegistries.createLookup();
		List<RecipeHolder<CraftingRecipe>> recipes = vanillaRecipes(registries);

		TabLayout layout = TabFolder.builtIn();
		ResolvedTabs tabs = TabResolver.resolve(layout, recipes, registries, TabResolver::modName);

		assertTrue(layout.tabs().stream().anyMatch(tab -> tab.id().equals("poke_balls")));
		assertEquals(List.of("wood", "stone", "colors", "tools", "redstone", "food", "utility", "materials"),
				tabs.tabs().stream().filter(tab -> !tab.automatic()).map(ResolvedTabs.Tab::id).toList());
		assertTrue(tabs.tabs().stream().flatMap(tab -> tab.slots().stream()).noneMatch(slot -> slot.variants().isEmpty()));
		assertFalse(recipes.isEmpty());
		assertEquals(recipes.stream().filter(holder -> !holder.value().isSpecial()).count(),
				tabs.recipeIds(false).size() + tabs.recipeIds(true).size());
	}

	@Test
	void smallGridShowsOnlyTheRecipesThatFit() {
		List<RecipeHolder<CraftingRecipe>> recipes = List.of(
				recipe("minecraft:stick", Items.STICK), bigRecipe("minecraft:stick_big", Items.STICK),
				bigRecipe("minecraft:chest", Items.CHEST), bigRecipe("big:barrel", Items.BARREL),
				recipe("mod:torch", Items.TORCH), bigRecipe("mod:torch_big", Items.TORCH), bigRecipe("mod:ladder", Items.LADDER));
		TabLayout layout = new TabLayout(List.of(tab("my_favorites", 1, List.of("chest"), List.of("stick"), List.of("torch")),
				tab("only_big", 2, List.of("chest")), tab("mixed", 3, List.of("chest", "stick"), List.of("chest"))));

		ResolvedTabs all = TabResolver.resolve(layout, recipes, RegistryAccess.EMPTY, name -> name);
		ResolvedTabs small = TabResolver.resolve(layout, TabResolver.recipesThatFit(recipes, CraftPlanner.INVENTORY_GRID), RegistryAccess.EMPTY, name -> name);

		assertEquals(List.of("my_favorites: minecraft:stick | mod:torch", "mixed: minecraft:stick", "auto:mod: mod:torch"), describe(small));
		assertEquals(List.of("my_favorites", "only_big", "mixed", "auto:big", "auto:mod"), all.tabs().stream().map(ResolvedTabs.Tab::id).toList());
		assertEquals(describe(all), describe(TabResolver.resolve(layout, TabResolver.recipesThatFit(recipes, CraftPlanner.TABLE_GRID),
				RegistryAccess.EMPTY, name -> name)));
	}

	@Test
	void nothingFittingMeansNoTabs() {
		List<RecipeHolder<CraftingRecipe>> recipes = List.of(bigRecipe("minecraft:chest", Items.CHEST));

		assertEquals(ResolvedTabs.EMPTY, TabResolver.resolve(new TabLayout(List.of(tab("t", 1, List.of("chest")))),
				TabResolver.recipesThatFit(recipes, CraftPlanner.INVENTORY_GRID), RegistryAccess.EMPTY, name -> name));
	}

	@Test
	void unknownNamespaceIsItsOwnModName() {
		assertEquals("Minecraft", TabResolver.modName("minecraft"));
		assertEquals("some_datapack", TabResolver.modName("some_datapack"));
	}

	@SuppressWarnings("unchecked")
	private static List<RecipeHolder<CraftingRecipe>> vanillaRecipes(HolderLookup.Provider registries) {
		List<RecipeHolder<CraftingRecipe>> recipes = new ArrayList<>();
		try (VanillaPackResources pack = ServerPacksSource.createVanillaPackSource()) {
			pack.listResources(PackType.SERVER_DATA, "minecraft", "recipe", (id, resource) -> {
				try (Reader reader = new InputStreamReader(resource.get(), StandardCharsets.UTF_8)) {
					Recipe<?> recipe = Recipe.CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), JsonParser.parseReader(reader)).getOrThrow();
					if (recipe instanceof CraftingRecipe) {
						recipes.add(new RecipeHolder<>(id, (CraftingRecipe) recipe));
					}
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			});
		}
		return recipes;
	}

	@SafeVarargs
	private static ResolvedTabs resolve(List<TabDefinition> tabs, RecipeHolder<CraftingRecipe>... recipes) {
		return TabResolver.resolve(new TabLayout(tabs), List.of(recipes), RegistryAccess.EMPTY, namespace -> "Mod " + namespace);
	}

	private static RecipeHolder<CraftingRecipe> recipe(String id, Item result) {
		return recipe(id, result, 1);
	}

	/** One ingredient too many for the inventory's grid. */
	private static RecipeHolder<CraftingRecipe> bigRecipe(String id, Item result) {
		return recipe(id, result, 5);
	}

	private static RecipeHolder<CraftingRecipe> recipe(String id, Item result, int ingredients) {
		return new RecipeHolder<>(ResourceLocation.parse(id), new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(result),
				NonNullList.withSize(ingredients, Ingredient.of(Items.DIRT))));
	}

	@SafeVarargs
	private static TabDefinition tab(String id, int order, List<String>... groups) {
		return new TabDefinition(id, id, ResourceLocation.parse("stick"), order,
				Arrays.stream(groups).map(group -> ids(group.toArray(String[]::new))).toList());
	}

	private static List<ResourceLocation> ids(String... ids) {
		return Arrays.stream(ids).map(ResourceLocation::parse).toList();
	}

	private static List<String> describe(ResolvedTabs tabs) {
		return tabs.tabs().stream().map(tab -> tab.id() + ": " + tab.slots().stream()
				.map(slot -> slot.variants().stream().map(variant -> variant.recipeId().toString()).collect(Collectors.joining(" ")))
				.collect(Collectors.joining(" | "))).toList();
	}
}
