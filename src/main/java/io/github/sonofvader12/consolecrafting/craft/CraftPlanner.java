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

	public static Outcome plan(CraftingRecipe recipe, List<ItemStack> slots, Level level, HolderLookup.Provider registries) {
		if (recipe.isSpecial() || !recipe.canCraftInDimensions(GRID_SIZE, GRID_SIZE)) {
			return Outcome.failed(CraftStatus.UNSUPPORTED_RECIPE);
		}

		List<Ingredient> layout = recipe.getIngredients();
		int width;
		int height;
		if (recipe instanceof ShapedRecipe shaped) {
			width = shaped.getWidth();
			height = shaped.getHeight();
		} else {
			// Unknown mod recipe types land here too; recipe.matches() below rejects them if position matters.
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
			return Outcome.failed(CraftStatus.UNSUPPORTED_RECIPE);
		}

		int[] slotFor = IngredientMatcher.match(needed, slots);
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
			grid.set(neededAt.get(i), slots.get(slotFor[i]).copyWithCount(1));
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
