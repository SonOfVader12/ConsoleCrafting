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
	private static final int GRID_SIZE = 3;

	private CraftPlanner() {
	}

	/** Exactly one of {@code plan} (on success) and a failure status is meaningful. */
	public record Outcome(CraftStatus status, CraftPlan plan) {
		private static Outcome failed(CraftStatus status) {
			return new Outcome(status, null);
		}
	}

	/**
	 * One filled cell of the 3x3 grid, for display.
	 *
	 * @param position index into the 3x3 grid, row by row
	 * @param supplied the item that would be used, or empty if there is none to use
	 * @param kept     if nothing is supplied, a matching item the player has but that is never used, such as a named one
	 */
	public record Cell(int position, Ingredient ingredient, ItemStack supplied, ItemStack kept) {
	}

	/** Where a recipe's ingredients go, using only as much of the grid as it needs. */
	private record Layout(int width, int height, List<Ingredient> needed, List<Integer> neededAt) {
		/** @return null if the recipe cannot be laid out on a crafting table */
		private static Layout of(CraftingRecipe recipe) {
			if (recipe.isSpecial() || !recipe.canCraftInDimensions(GRID_SIZE, GRID_SIZE)) {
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
				width = Math.min(layout.size(), GRID_SIZE);
				height = Math.ceilDiv(layout.size(), GRID_SIZE);
			}

			List<Ingredient> needed = new ArrayList<>();
			List<Integer> neededAt = new ArrayList<>();
			for (int position = 0; position < layout.size(); position++) {
				if (!layout.get(position).isEmpty()) {
					needed.add(layout.get(position));
					neededAt.add(position);
				}
			}
			if (needed.isEmpty() || width > GRID_SIZE || height > GRID_SIZE || layout.size() > width * height) {
				return null;
			}
			return new Layout(width, height, needed, neededAt);
		}
	}

	/** Shows which ingredients {@code slots} can supply. Empty if the recipe is unsupported. */
	public static List<Cell> preview(CraftingRecipe recipe, List<ItemStack> slots) {
		Layout layout = Layout.of(recipe);
		if (layout == null) {
			return List.of();
		}
		int[] slotFor = IngredientMatcher.matchAsManyAsPossible(layout.needed(), slots);
		List<Cell> cells = new ArrayList<>();
		for (int i = 0; i < slotFor.length; i++) {
			int position = layout.neededAt().get(i);
			Ingredient ingredient = layout.needed().get(i);
			boolean missing = slotFor[i] == IngredientMatcher.UNASSIGNED;
			cells.add(new Cell(position / layout.width() * GRID_SIZE + position % layout.width(), ingredient,
					missing ? ItemStack.EMPTY : slots.get(slotFor[i]).copyWithCount(1),
					missing ? IngredientMatcher.findProtected(ingredient, slots).copyWithCount(1) : ItemStack.EMPTY));
		}
		return cells;
	}

	public static Outcome plan(CraftingRecipe recipe, List<ItemStack> slots, Level level, HolderLookup.Provider registries) {
		Layout layout = Layout.of(recipe);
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
