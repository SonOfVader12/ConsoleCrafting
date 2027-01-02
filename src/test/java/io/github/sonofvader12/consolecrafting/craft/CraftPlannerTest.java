package io.github.sonofvader12.consolecrafting.craft;

import static io.github.sonofvader12.consolecrafting.craft.CraftPlanner.INVENTORY_GRID;
import static io.github.sonofvader12.consolecrafting.craft.CraftPlanner.TABLE_GRID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import net.minecraft.SharedConstants;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.FireworkRocketRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.PotDecorations;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class CraftPlannerTest {
	private static final int INVENTORY_SIZE = 36;

	@BeforeAll
	static void bootstrapMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void shapedCraftTakesFromStacksAndAddsResult() {
		List<ItemStack> slots = inventory(stack(Items.OAK_PLANKS, 10));

		assertEquals(List.of(), craft(sticks(), slots));

		assertCounts(slots, Map.of(Items.OAK_PLANKS, 8, Items.STICK, 4));
	}

	@Test
	void oneStackCanFillSeveralCellsButOnlyAsFarAsItsCount() {
		CraftingRecipe chest = shaped(new ItemStack(Items.CHEST), Map.of('#', Ingredient.of(Items.OAK_PLANKS)), "###", "# #", "###");

		assertRejected(CraftStatus.MISSING_INGREDIENTS, chest, inventory(stack(Items.OAK_PLANKS, 7)));

		List<ItemStack> exact = inventory(stack(Items.OAK_PLANKS, 3), stack(Items.OAK_PLANKS, 5));
		assertEquals(List.of(), craft(chest, exact));
		assertCounts(exact, Map.of(Items.CHEST, 1));
	}

	@Test
	void shapedInputKeepsItsLayout() {
		CraftingRecipe recipe = shaped(new ItemStack(Items.FISHING_ROD),
				Map.of('#', Ingredient.of(Items.STICK), 'X', Ingredient.of(Items.STRING)), "  #", " #X", "# X");

		CraftPlan plan = plan(recipe, inventory(stack(Items.STRING, 2), stack(Items.STICK, 3))).plan();

		assertEquals(
				List.of(Items.AIR, Items.AIR, Items.STICK, Items.AIR, Items.STICK, Items.STRING, Items.STICK, Items.AIR, Items.STRING),
				plan.input().items().stream().map(ItemStack::getItem).toList());
	}

	@Test
	void shapelessCraftWorksWhateverTheSlotOrder() {
		CraftingRecipe recipe = shapeless(new ItemStack(Items.FLINT_AND_STEEL), Ingredient.of(Items.IRON_INGOT), Ingredient.of(Items.FLINT));
		List<ItemStack> slots = inventory(stack(Items.FLINT, 2), stack(Items.DIRT, 1), stack(Items.IRON_INGOT, 1));

		assertEquals(List.of(), craft(recipe, slots));

		assertCounts(slots, Map.of(Items.FLINT, 1, Items.DIRT, 1, Items.FLINT_AND_STEEL, 1));
	}

	@Test
	void overlappingIngredientsGiveTheScarceItemToTheStrictOne() {
		Ingredient anyPlanks = Ingredient.of(Items.OAK_PLANKS, Items.BIRCH_PLANKS);
		Ingredient oakOnly = Ingredient.of(Items.OAK_PLANKS);
		for (CraftingRecipe recipe : List.of(
				shapeless(new ItemStack(Items.BARREL), anyPlanks, oakOnly),
				shapeless(new ItemStack(Items.BARREL), oakOnly, anyPlanks),
				shaped(new ItemStack(Items.BARREL), Map.of('A', anyPlanks, 'O', oakOnly), "AO"))) {
			List<ItemStack> slots = inventory(stack(Items.OAK_PLANKS, 1), stack(Items.BIRCH_PLANKS, 1));
			assertEquals(List.of(), craft(recipe, slots));
			assertCounts(slots, Map.of(Items.BARREL, 1));
		}
	}

	/** Compares the matcher with trying every possibility, then checks that no craft creates or loses items. */
	@Test
	void randomOverlapsAgreeWithBruteForceAndConserveItems() {
		Random random = new Random(1211);
		List<Item> pool = List.of(Items.OAK_PLANKS, Items.BIRCH_PLANKS, Items.SPRUCE_PLANKS, Items.JUNGLE_PLANKS);
		int possible = 0;
		int impossible = 0;
		for (int round = 0; round < 3000; round++) {
			Ingredient[] ingredients = new Ingredient[1 + random.nextInt(6)];
			for (int i = 0; i < ingredients.length; i++) {
				List<Item> options = new ArrayList<>(pool);
				Collections.shuffle(options, random);
				ingredients[i] = Ingredient.of(options.subList(0, 1 + random.nextInt(3)).toArray(ItemLike[]::new));
			}
			ItemStack[] stacks = new ItemStack[1 + random.nextInt(5)];
			for (int i = 0; i < stacks.length; i++) {
				stacks[i] = stack(pool.get(random.nextInt(pool.size())), 1 + random.nextInt(3));
			}
			List<ItemStack> slots = inventory(stacks);
			CraftingRecipe recipe = shapeless(new ItemStack(Items.BARREL), ingredients);
			int before = total(slots);

			CraftPlanner.Outcome outcome = plan(recipe, slots);
			assertEquals(before, total(slots), "planning must not change the inventory");

			if (bruteForce(ingredients, 0, slots, new int[slots.size()])) {
				possible++;
				assertEquals(CraftStatus.CRAFTED, outcome.status());
				assertEquals(List.of(), outcome.plan().applyTo(slots, crafted -> { }));
				assertEquals(before - ingredients.length + 1, total(slots));
			} else {
				impossible++;
				assertEquals(CraftStatus.MISSING_INGREDIENTS, outcome.status());
			}
		}
		assertTrue(possible > 300 && impossible > 300, "both cases must be well covered: " + possible + "/" + impossible);
	}

	@Test
	void fullInventoryWorksWhenConsumingFreesASlot() {
		List<ItemStack> slots = fullInventory(stack(Items.OAK_PLANKS, 2));

		assertEquals(List.of(), craft(sticks(), slots));

		assertCounts(slots, Map.of(Items.STICK, 4, Items.DIRT, 35 * 64));
	}

	@Test
	void fullInventoryPrefersTheStackThatFreesASlot() {
		List<ItemStack> slots = fullInventory(stack(Items.OAK_PLANKS, 64), stack(Items.OAK_PLANKS, 2));

		assertEquals(List.of(), craft(sticks(), slots));

		assertCounts(slots, Map.of(Items.OAK_PLANKS, 64, Items.STICK, 4, Items.DIRT, 34 * 64));
	}

	@Test
	void fullInventoryRejectsWhenNoSlotIsFreed() {
		assertRejected(CraftStatus.NO_ROOM, sticks(), fullInventory(stack(Items.OAK_PLANKS, 3)));
	}

	@Test
	void fullInventoryRejectsWhenTheResultOnlyPartlyFits() {
		assertRejected(CraftStatus.NO_ROOM, sticks(), fullInventory(stack(Items.OAK_PLANKS, 3), stack(Items.STICK, 61)));
	}

	@Test
	void fullInventoryCanTopUpExistingStacks() {
		List<ItemStack> slots = fullInventory(stack(Items.OAK_PLANKS, 3), stack(Items.STICK, 62), stack(Items.STICK, 62));

		assertEquals(List.of(), craft(sticks(), slots));

		assertCounts(slots, Map.of(Items.OAK_PLANKS, 1, Items.STICK, 128, Items.DIRT, 33 * 64));
	}

	@Test
	void resultNeverJoinsAStackWithDifferentComponents() {
		assertRejected(CraftStatus.NO_ROOM, sticks(), fullInventory(stack(Items.OAK_PLANKS, 3), named(stack(Items.STICK, 1))));
	}

	@Test
	void leftoversGoToTheInventory() {
		List<ItemStack> slots = inventory(stack(Items.HONEY_BOTTLE, 6));

		assertEquals(List.of(), craft(honeyBlock(), slots));

		assertCounts(slots, Map.of(Items.HONEY_BOTTLE, 2, Items.GLASS_BOTTLE, 4, Items.HONEY_BLOCK, 1));
	}

	@Test
	void leftoversWithoutRoomAreReturnedToTheCaller() {
		List<ItemStack> slots = fullInventory(stack(Items.HONEY_BOTTLE, 6), stack(Items.HONEY_BLOCK, 1), stack(Items.GLASS_BOTTLE, 63));

		List<ItemStack> overflow = craft(honeyBlock(), slots);

		assertCounts(slots, Map.of(Items.HONEY_BOTTLE, 2, Items.GLASS_BOTTLE, 64, Items.HONEY_BLOCK, 2, Items.DIRT, 33 * 64));
		assertCounts(overflow, Map.of(Items.GLASS_BOTTLE, 3));
	}

	@Test
	void resultTakesTheLastFreeSlotBeforeLeftovers() {
		List<ItemStack> slots = fullInventory(stack(Items.HONEY_BOTTLE, 4));

		List<ItemStack> overflow = craft(honeyBlock(), slots);

		assertCounts(slots, Map.of(Items.HONEY_BLOCK, 1, Items.DIRT, 35 * 64));
		assertCounts(overflow, Map.of(Items.GLASS_BOTTLE, 4));
	}

	@Test
	void missingIngredientsChangeNothing() {
		assertRejected(CraftStatus.MISSING_INGREDIENTS, sticks(), inventory());
		assertRejected(CraftStatus.MISSING_INGREDIENTS, sticks(), inventory(stack(Items.OAK_PLANKS, 1), stack(Items.DIRT, 64)));
	}

	@Test
	void protectedItemsAreNeverConsumed() {
		for (ItemStack valuable : protectedStacks()) {
			CraftingRecipe recipe = shapeless(new ItemStack(Items.DISPENSER), Ingredient.of(valuable.getItem()));
			assertRejected(CraftStatus.MISSING_INGREDIENTS, recipe, inventory(valuable.copy()));

			List<ItemStack> slots = inventory(valuable.copy(), stack(valuable.getItem(), 1));
			assertEquals(List.of(), craft(recipe, slots));
			assertTrue(ItemStack.matches(valuable, slots.get(0)), "the plain copy must be used instead of " + valuable);
			assertEquals(2, total(slots));
		}
	}

	private static List<ItemStack> protectedStacks() {
		ItemStack damaged = stack(Items.BOW, 1);
		damaged.setDamageValue(1);

		var enchantments = VanillaRegistries.createLookup().lookupOrThrow(Registries.ENCHANTMENT);
		ItemStack enchanted = stack(Items.BOW, 1);
		enchanted.enchant(enchantments.getOrThrow(Enchantments.POWER), 1);
		ItemStack book = stack(Items.ENCHANTED_BOOK, 1);
		book.enchant(enchantments.getOrThrow(Enchantments.POWER), 1);

		ItemStack filledBox = stack(Items.SHULKER_BOX, 1);
		filledBox.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(stack(Items.DIAMOND, 5))));

		ItemStack loaded = with(Items.CROSSBOW, DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(stack(Items.ARROW, 1)));
		ItemStack pot = with(Items.DECORATED_POT, DataComponents.POT_DECORATIONS,
				new PotDecorations(Items.BRICK, Items.ANGLER_POTTERY_SHERD, Items.BRICK, Items.BRICK));
		ItemStack draft = with(Items.WRITABLE_BOOK, DataComponents.WRITABLE_BOOK_CONTENT,
				new WritableBookContent(List.of(Filterable.passThrough("Diary"))));
		ItemStack lodestone = with(Items.COMPASS, DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.empty(), true));

		return List.of(damaged, enchanted, book, named(stack(Items.BOW, 1)), filledBox, loaded, pot, draft, lodestone,
				with(Items.STICK, DataComponents.CUSTOM_DATA, data()),
				with(Items.ARMOR_STAND, DataComponents.ENTITY_DATA, data()),
				with(Items.AXOLOTL_BUCKET, DataComponents.BUCKET_ENTITY_DATA, data()),
				// Not in the registry, so its owner is unknown. CraftRequestGameTest covers a registered modded one.
				with(Items.CHEST, DataComponentType.<String>builder().persistent(Codec.STRING).build(), "contents"));
	}

	/** Having the component is not enough: it must hold something that a new item would not. */
	@Test
	void emptyOrDefaultDataIsNotProtected() {
		ItemStack plainPot = with(Items.DECORATED_POT, DataComponents.POT_DECORATIONS,
				new PotDecorations(Items.BRICK, Items.BRICK, Items.BRICK, Items.BRICK));
		for (ItemStack ordinary : List.of(plainPot, stack(Items.CROSSBOW, 1), stack(Items.WRITABLE_BOOK, 1), stack(Items.AXOLOTL_BUCKET, 1),
				with(Items.STICK, DataComponents.CUSTOM_DATA, CustomData.EMPTY),
				with(Items.STICK, DataComponents.RARITY, Rarity.EPIC),
				with(Items.LEATHER_BOOTS, DataComponents.DYED_COLOR, new DyedItemColor(0xFF0000, true)))) {
			List<ItemStack> slots = inventory(ordinary);
			assertEquals(List.of(), craft(shapeless(new ItemStack(Items.DISPENSER), Ingredient.of(ordinary.getItem())), slots));
			assertCounts(slots, Map.of(Items.DISPENSER, 1));
		}
	}

	private static CustomData data() {
		CompoundTag tag = new CompoundTag();
		tag.putInt("Variant", 4);
		return CustomData.of(tag);
	}

	private static <T> ItemStack with(Item item, DataComponentType<T> type, T value) {
		ItemStack stack = stack(item, 1);
		stack.set(type, value);
		return stack;
	}

	@Test
	void emptyContainerIsNotProtected() {
		CraftingRecipe recipe = shapeless(new ItemStack(Items.DISPENSER), Ingredient.of(Items.SHULKER_BOX));
		List<ItemStack> slots = inventory(stack(Items.SHULKER_BOX, 1));

		assertEquals(List.of(), craft(recipe, slots));
		assertCounts(slots, Map.of(Items.DISPENSER, 1));
	}

	@Test
	void specialRecipesAreRejected() {
		assertRejected(CraftStatus.UNSUPPORTED_RECIPE, new FireworkRocketRecipe(CraftingBookCategory.MISC),
				inventory(stack(Items.PAPER, 1), stack(Items.GUNPOWDER, 1)));
	}

	@Test
	void recipeWithItsOwnExtraRuleIsRespected() {
		CraftingRecipe picky = new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.BARREL),
				NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.DIRT))) {
			@Override
			public boolean matches(CraftingInput input, Level level) {
				return false;
			}
		};

		assertRejected(CraftStatus.RECIPE_MISMATCH, picky, inventory(stack(Items.DIRT, 1)));
	}

	@Test
	void changesMadeByTheCraftedCallbackAreKept() {
		List<ItemStack> slots = inventory(stack(Items.OAK_PLANKS, 2));
		CraftPlan plan = plan(sticks(), slots).plan();

		plan.applyTo(slots, CraftPlannerTest::named);

		assertTrue(slots.get(0).is(Items.STICK) && slots.get(0).has(DataComponents.CUSTOM_NAME));
		assertEquals(4, total(slots));
	}

	@Test
	void previewPlacesIngredientsInTheThreeByThreeGrid() {
		List<CraftPlanner.Cell> shaped = CraftPlanner.preview(sticks(), TABLE_GRID, inventory(stack(Items.OAK_PLANKS, 2)));
		assertEquals(List.of(0, 3), shaped.stream().map(CraftPlanner.Cell::position).toList());

		Ingredient flint = Ingredient.of(Items.FLINT);
		List<CraftPlanner.Cell> shapeless = CraftPlanner.preview(
				shapeless(new ItemStack(Items.STONE), flint, flint, flint, flint), TABLE_GRID, inventory());
		assertEquals(List.of(0, 1, 2, 3), shapeless.stream().map(CraftPlanner.Cell::position).toList());
	}

	@Test
	void previewMarksOnlyWhatIsReallyMissing() {
		Ingredient anyPlanks = Ingredient.of(Items.OAK_PLANKS, Items.BIRCH_PLANKS);
		CraftingRecipe recipe = shapeless(new ItemStack(Items.BARREL), anyPlanks, Ingredient.of(Items.OAK_PLANKS), Ingredient.of(Items.STRING));
		List<ItemStack> slots = inventory(stack(Items.OAK_PLANKS, 1), stack(Items.BIRCH_PLANKS, 1));

		assertEquals(List.of(Items.BIRCH_PLANKS, Items.OAK_PLANKS, Items.AIR),
				CraftPlanner.preview(recipe, TABLE_GRID, slots).stream().map(cell -> cell.supplied().getItem()).toList());
		assertCounts(slots, Map.of(Items.OAK_PLANKS, 1, Items.BIRCH_PLANKS, 1));
	}

	@Test
	void previewTellsProtectedFromMissing() {
		Ingredient stick = Ingredient.of(Items.STICK);
		CraftingRecipe recipe = shapeless(new ItemStack(Items.BARREL), stick, stick, Ingredient.of(Items.STRING));
		List<ItemStack> slots = inventory(named(stack(Items.STICK, 5)), stack(Items.STICK, 1));

		List<CraftPlanner.Cell> cells = CraftPlanner.preview(recipe, TABLE_GRID, slots);

		assertEquals(List.of(Items.STICK, Items.AIR, Items.AIR), cells.stream().map(cell -> cell.supplied().getItem()).toList());
		assertEquals(List.of(Items.AIR, Items.STICK, Items.AIR), cells.stream().map(cell -> cell.kept().getItem()).toList());
		assertTrue(ItemStack.matches(named(stack(Items.STICK, 1)), cells.get(1).kept()));
	}

	/** Positions are row * gridSize + column, so the second row starts at 2 in the inventory's grid and at 3 in the table's. */
	@Test
	void shapedRecipesFitByTheirWidthAndHeight() {
		assertLayout(List.of(0, 2), List.of(0, 3), dirt("#", "#"));
		assertLayout(List.of(0, 1), List.of(0, 1), dirt("##"));
		assertLayout(List.of(0, 1, 2, 3), List.of(0, 1, 3, 4), dirt("##", "##"));
		assertLayout(List.of(1, 2), List.of(1, 3), dirt(" #", "# "));
		assertLayout(null, List.of(0, 1, 2), dirt("###"));
		assertLayout(null, List.of(0, 3, 6), dirt("#", "#", "#"));
		assertLayout(null, List.of(0, 1, 2, 3, 4, 5, 6, 7, 8), dirt("###", "###", "###"));
		assertLayout(null, List.of(0, 2), dirt("# #"));
	}

	@Test
	void shapelessRecipesFitByTheirNumberOfIngredients() {
		assertLayout(List.of(0), List.of(0), shapelessDirt(1));
		assertLayout(List.of(0, 1), List.of(0, 1), shapelessDirt(2));
		assertLayout(List.of(0, 1, 2), List.of(0, 1, 2), shapelessDirt(3));
		assertLayout(List.of(0, 1, 2, 3), List.of(0, 1, 2, 3), shapelessDirt(4));
		assertLayout(null, List.of(0, 1, 2, 3, 4), shapelessDirt(5));
	}

	@Test
	void shapelessInputIsTwoByTwoInTheInventoryGrid() {
		List<ItemStack> slots = inventory(stack(Items.DIRT, 9));

		CraftingInput small = CraftPlanner.plan(shapelessDirt(4), INVENTORY_GRID, slots, null, RegistryAccess.EMPTY).plan().input();
		CraftingInput big = CraftPlanner.plan(shapelessDirt(4), TABLE_GRID, slots, null, RegistryAccess.EMPTY).plan().input();

		assertEquals(List.of(2, 2), List.of(small.width(), small.height()));
		assertEquals(List.of(3, 2), List.of(big.width(), big.height()));
	}

	@Test
	void inventoryGridReturnsLeftovers() {
		List<ItemStack> slots = fullInventory(stack(Items.HONEY_BOTTLE, 6), stack(Items.HONEY_BLOCK, 1), stack(Items.GLASS_BOTTLE, 63));

		CraftPlan plan = CraftPlanner.plan(honeyBlock(), INVENTORY_GRID, slots, null, RegistryAccess.EMPTY).plan();
		List<ItemStack> overflow = plan.applyTo(slots, crafted -> { });

		assertCounts(slots, Map.of(Items.HONEY_BOTTLE, 2, Items.GLASS_BOTTLE, 64, Items.HONEY_BLOCK, 2, Items.DIRT, 33 * 64));
		assertCounts(overflow, Map.of(Items.GLASS_BOTTLE, 3));
	}

	@Test
	void specialRecipesFitNoGrid() {
		assertFalse(CraftPlanner.fits(new FireworkRocketRecipe(CraftingBookCategory.MISC), INVENTORY_GRID));
		assertFalse(CraftPlanner.fits(new FireworkRocketRecipe(CraftingBookCategory.MISC), TABLE_GRID));
	}

	@Test
	void recipesThatWronglyClaimToFitAreMeasured() {
		ShapedRecipePattern wide = ShapedRecipePattern.of(Map.of('#', Ingredient.of(Items.DIRT)), "###");
		CraftingRecipe shaped = new ShapedRecipe("", CraftingBookCategory.MISC, wide, new ItemStack(Items.BARREL)) {
			@Override
			public boolean canCraftInDimensions(int width, int height) {
				return true;
			}
		};
		assertLayout(null, List.of(0, 1, 2), shaped);
		assertLayout(null, List.of(0, 1, 2, 3, 4), claimsToFitAnywhere(5, true));
		assertLayout(List.of(0, 1, 2, 3), List.of(0, 1, 2, 3), claimsToFitAnywhere(4, true));
	}

	/** Nothing tells that such a recipe needs a row of three, so it counts as fitting. Its own check must then refuse it. */
	@Test
	void unknownRecipeWithALayoutOfItsOwnIsRefusedWithoutChangingAnything() {
		CraftingRecipe row = claimsToFitAnywhere(3, false);
		List<ItemStack> slots = inventory(stack(Items.DIRT, 9));

		assertEquals(CraftStatus.RECIPE_MISMATCH, CraftPlanner.plan(row, INVENTORY_GRID, slots, null, RegistryAccess.EMPTY).status());
		assertCounts(slots, Map.of(Items.DIRT, 9));
		assertEquals(CraftStatus.CRAFTED, plan(row, slots).status());
	}

	/** @param anyShape whether it can also be crafted in other shapes than one row */
	private static CraftingRecipe claimsToFitAnywhere(int count, boolean anyShape) {
		return new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.BARREL),
				NonNullList.withSize(count, Ingredient.of(Items.DIRT))) {
			@Override
			public boolean canCraftInDimensions(int width, int height) {
				return true;
			}

			@Override
			public boolean matches(CraftingInput input, Level level) {
				return super.matches(input, level) && (anyShape || input.height() == 1);
			}
		};
	}

	/** Checks fits, plan and preview together, because they must agree. The expected positions are null if it must not fit. */
	private static void assertLayout(List<Integer> inInventory, List<Integer> atTable, CraftingRecipe recipe) {
		for (int gridSize : List.of(INVENTORY_GRID, TABLE_GRID)) {
			List<Integer> expected = gridSize == INVENTORY_GRID ? inInventory : atTable;
			List<ItemStack> slots = inventory(stack(Items.DIRT, 20));

			assertEquals(expected != null, CraftPlanner.fits(recipe, gridSize));
			assertEquals(expected == null ? List.of() : expected,
					CraftPlanner.preview(recipe, gridSize, slots).stream().map(CraftPlanner.Cell::position).toList());
			CraftPlanner.Outcome outcome = CraftPlanner.plan(recipe, gridSize, slots, null, RegistryAccess.EMPTY);
			assertCounts(slots, Map.of(Items.DIRT, 20));
			if (expected == null) {
				assertEquals(CraftStatus.UNSUPPORTED_RECIPE, outcome.status());
			} else {
				assertEquals(CraftStatus.CRAFTED, outcome.status());
				assertEquals(List.of(), outcome.plan().applyTo(slots, crafted -> { }));
				assertCounts(slots, Map.of(Items.DIRT, 20 - expected.size(), Items.BARREL, 1));
			}
		}
	}

	private static CraftingRecipe dirt(String... rows) {
		return shaped(new ItemStack(Items.BARREL), Map.of('#', Ingredient.of(Items.DIRT)), rows);
	}

	private static CraftingRecipe shapelessDirt(int count) {
		return new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.BARREL), NonNullList.withSize(count, Ingredient.of(Items.DIRT)));
	}

	private static CraftingRecipe sticks() {
		return shaped(new ItemStack(Items.STICK, 4), Map.of('#', Ingredient.of(Items.OAK_PLANKS, Items.BIRCH_PLANKS)), "#", "#");
	}

	private static CraftingRecipe honeyBlock() {
		return shaped(new ItemStack(Items.HONEY_BLOCK), Map.of('#', Ingredient.of(Items.HONEY_BOTTLE)), "##", "##");
	}

	private static CraftingRecipe shaped(ItemStack result, Map<Character, Ingredient> key, String... rows) {
		return new ShapedRecipe("", CraftingBookCategory.MISC, ShapedRecipePattern.of(key, rows), result);
	}

	private static CraftingRecipe shapeless(ItemStack result, Ingredient... ingredients) {
		return new ShapelessRecipe("", CraftingBookCategory.MISC, result, NonNullList.of(Ingredient.EMPTY, ingredients));
	}

	private static ItemStack stack(Item item, int count) {
		return new ItemStack(item, count);
	}

	private static ItemStack named(ItemStack stack) {
		stack.set(DataComponents.CUSTOM_NAME, Component.literal("Keepsake"));
		return stack;
	}

	private static List<ItemStack> inventory(ItemStack... stacks) {
		List<ItemStack> slots = new ArrayList<>(Arrays.asList(stacks));
		while (slots.size() < INVENTORY_SIZE) {
			slots.add(ItemStack.EMPTY);
		}
		return slots;
	}

	private static List<ItemStack> fullInventory(ItemStack... stacks) {
		List<ItemStack> slots = inventory(stacks);
		slots.replaceAll(stack -> stack.isEmpty() ? stack(Items.DIRT, 64) : stack);
		return slots;
	}

	private static CraftPlanner.Outcome plan(CraftingRecipe recipe, List<ItemStack> slots) {
		return CraftPlanner.plan(recipe, TABLE_GRID, slots, null, RegistryAccess.EMPTY);
	}

	private static List<ItemStack> craft(CraftingRecipe recipe, List<ItemStack> slots) {
		CraftPlanner.Outcome outcome = plan(recipe, slots);
		assertEquals(CraftStatus.CRAFTED, outcome.status());
		return outcome.plan().applyTo(slots, crafted -> { });
	}

	private static void assertRejected(CraftStatus expected, CraftingRecipe recipe, List<ItemStack> slots) {
		List<ItemStack> before = slots.stream().map(ItemStack::copy).toList();
		assertEquals(expected, plan(recipe, slots).status());
		assertTrue(ItemStack.listMatches(before, slots), "a rejected craft must change nothing");
	}

	private static void assertCounts(List<ItemStack> stacks, Map<Item, Integer> expected) {
		Map<Item, Integer> counts = new HashMap<>();
		for (ItemStack stack : stacks) {
			if (!stack.isEmpty()) {
				assertTrue(stack.getCount() <= stack.getMaxStackSize(), "oversized stack: " + stack);
				counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
			}
		}
		assertEquals(expected, counts);
	}

	private static int total(List<ItemStack> slots) {
		return slots.stream().mapToInt(ItemStack::getCount).sum();
	}

	private static boolean bruteForce(Ingredient[] ingredients, int next, List<ItemStack> slots, int[] taken) {
		if (next == ingredients.length) {
			return true;
		}
		for (int slot = 0; slot < slots.size(); slot++) {
			if (taken[slot] < slots.get(slot).getCount() && ingredients[next].test(slots.get(slot))) {
				taken[slot]++;
				if (bruteForce(ingredients, next + 1, slots, taken)) {
					return true;
				}
				taken[slot]--;
			}
		}
		return false;
	}
}
