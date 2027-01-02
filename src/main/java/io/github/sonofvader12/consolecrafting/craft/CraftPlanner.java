package io.github.sonofvader12.consolecrafting.craft;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

/** Works out a craft without changing anything. Knows nothing about players, menus or networking. */
public final class CraftPlanner {
	/** The width and height of the crafting table's grid. */
	public static final int TABLE_GRID = 3;
	/** The width and height of the grid in the player's inventory. */
	public static final int INVENTORY_GRID = 2;

	private CraftPlanner() {
	}

	/** Exactly one of {@code plan} (on success) and a failure status is meaningful. */
	public record Outcome(CraftStatus status, CraftPlan plan) {
		private static Outcome failed(CraftStatus status) {
			return new Outcome(status, null);
		}
	}

	/**
	 * One filled cell of the grid, for display.
	 *
	 * @param position index into the grid that was asked for, row by row: {@code row * gridSize + column}. So the
	 *                 first cell of the second row is 3 in the table's grid and 2 in the inventory's
	 * @param supplied the item that would be used, or empty if there is none to use
	 * @param kept     if nothing is supplied, a matching item the player has but that is never used, such as a named one
	 */
	public record Cell(int position, Ingredient ingredient, ItemStack supplied, ItemStack kept) {
	}

	/** Where a recipe's ingredients go, using only as much of the grid as it needs. */
	private record Layout(int width, int height, List<Ingredient> needed, List<Integer> neededAt) {
		/** @return null if the recipe cannot be laid out in a grid of this width and height */
		private static Layout of(CraftingRecipe recipe, int gridSize) {
			if (recipe.isSpecial() || !recipe.canCraftInDimensions(gridSize, gridSize)) {
				return null;
			}

			List<Ingredient> layout = recipe.getIngredients();
			int width;
			int height;
			if (recipe instanceof ShapedRecipe shaped) {
				width = shaped.getWidth();
				height = shaped.getHeight();
			} else {
				// Unknown mod recipe types land here too; recipe.matches() in plan() rejects them if position matters.
				layout = layout.stream().filter(ingredient -> !ingredient.isEmpty()).toList();
				width = Math.min(layout.size(), gridSize);
				height = Math.ceilDiv(layout.size(), gridSize);
			}

			List<Ingredient> needed = new ArrayList<>();
			List<Integer> neededAt = new ArrayList<>();
			for (int position = 0; position < layout.size(); position++) {
				if (!layout.get(position).isEmpty()) {
					needed.add(layout.get(position));
					neededAt.add(position);
				}
			}
			// Checked although the recipe said that it fits, because a mod's recipe may be wrong about that.
			if (needed.isEmpty() || width > gridSize || height > gridSize || layout.size() > width * height) {
				return null;
			}
			return new Layout(width, height, needed, neededAt);
		}
	}

	/**
	 * Whether a recipe can be laid out in a grid of this width and height. False for special recipes. The server and
	 * the tabs both ask this, so that the screen never offers a recipe that the server refuses for its size.
	 */
	public static boolean fits(CraftingRecipe recipe, int gridSize) {
		return Layout.of(recipe, gridSize) != null;
	}

	/** Shows which ingredients {@code slots} can supply. Empty if the recipe is unsupported or does not fit the grid. */
	public static List<Cell> preview(CraftingRecipe recipe, int gridSize, List<ItemStack> slots) {
		Layout layout = Layout.of(recipe, gridSize);
		if (layout == null) {
			return List.of();
		}
		int[] slotFor = IngredientMatcher.matchAsManyAsPossible(layout.needed(), slots);
		List<Cell> cells = new ArrayList<>();
		for (int i = 0; i < slotFor.length; i++) {
			int position = layout.neededAt().get(i);
			Ingredient ingredient = layout.needed().get(i);
			boolean missing = slotFor[i] == IngredientMatcher.UNASSIGNED;
			cells.add(new Cell(position / layout.width() * gridSize + position % layout.width(), ingredient,
					missing ? ItemStack.EMPTY : slots.get(slotFor[i]).copyWithCount(1),
					missing ? IngredientMatcher.findProtected(ingredient, slots).copyWithCount(1) : ItemStack.EMPTY));
		}
		return cells;
	}

	/** @param gridSize the width and height of the grid, such as {@link #TABLE_GRID} */
	public static Outcome plan(CraftingRecipe recipe, int gridSize, List<ItemStack> slots, Level level, HolderLookup.Provider registries) {
		Layout layout = Layout.of(recipe, gridSize);
		if (layout == null) {
			return Outcome.failed(CraftStatus.UNSUPPORTED_RECIPE);
		}
		int width = layout.width();
		int height = layout.height();

		int[] slotFor = IngredientMatcher.match(layout.needed(), slots);
		if (slotFor == null) {
			return Outcome.failed(CraftStatus.MISSING_INGREDIENTS);
		}

		int[] consumed = new int[slots.size()];
		List<ItemStack> grid = new ArrayList<>();
		for (int cell = 0; cell < width * height; cell++) {
			grid.add(ItemStack.EMPTY);
		}
		for (int i = 0; i < slotFor.length; i++) {
			consumed[slotFor[i]]++;
			grid.set(layout.neededAt().get(i), slots.get(slotFor[i]).copyWithCount(1));
		}

		CraftingInput input = CraftingInput.of(width, height, grid);
		if (!recipe.matches(input, level)) {
			return Outcome.failed(CraftStatus.RECIPE_MISMATCH);
		}
		ItemStack result = recipe.assemble(input, registries).copy();
		if (result.isEmpty()) {
			return Outcome.failed(CraftStatus.UNSUPPORTED_RECIPE);
		}
		List<ItemStack> leftovers = recipe.getRemainingItems(input).stream()
				.filter(stack -> !stack.isEmpty())
				.map(ItemStack::copy)
				.toList();

		CraftPlan plan = new CraftPlan(input, consumed, result, leftovers);
		return plan.resultFits(slots) ? new Outcome(CraftStatus.CRAFTED, plan) : Outcome.failed(CraftStatus.NO_ROOM);
	}
}
