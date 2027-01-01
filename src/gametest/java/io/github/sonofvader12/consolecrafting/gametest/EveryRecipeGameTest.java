package io.github.sonofvader12.consolecrafting.gametest;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.github.sonofvader12.consolecrafting.craft.CraftPlanner;
import io.github.sonofvader12.consolecrafting.craft.CraftStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

/** Plans every loaded crafting recipe, Cobblemon's included, so a mod recipe the planner cannot handle shows up here. */
public class EveryRecipeGameTest implements FabricGameTest {
	@GameTest(template = EMPTY_STRUCTURE)
	public void everyRecipeWithAFixedResultCanBeCrafted(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Map<String, Integer> craftable = new TreeMap<>();
		Map<String, Integer> special = new TreeMap<>();
		List<String> failures = new ArrayList<>();

		for (RecipeHolder<CraftingRecipe> holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
			CraftingRecipe recipe = holder.value();
			String namespace = holder.id().getNamespace();
			if (recipe.isSpecial()) {
				special.merge(namespace, 1, Integer::sum);
				continue;
			}

			NonNullList<ItemStack> slots = NonNullList.withSize(Inventory.INVENTORY_SIZE, ItemStack.EMPTY);
			int slot = 0;
			for (Ingredient ingredient : recipe.getIngredients()) {
				if (ingredient.getItems().length > 0) {
					slots.set(slot++, ingredient.getItems()[0].copyWithCount(1));
				}
			}

			CraftPlanner.Outcome outcome = CraftPlanner.plan(recipe, slots, level, level.registryAccess());
			if (outcome.status() != CraftStatus.CRAFTED) {
				failures.add(holder.id() + ": " + outcome.status());
			} else if (!ItemStack.isSameItem(outcome.plan().result(), recipe.getResultItem(level.registryAccess()))) {
				failures.add(holder.id() + ": crafted " + outcome.plan().result());
			} else {
				craftable.merge(namespace, 1, Integer::sum);
			}
		}

		ConsoleCrafting.LOGGER.info("Recipe sweep: craftable {}, special {}, failures {}", craftable, special, failures);
		helper.assertTrue(craftable.getOrDefault("cobblemon", 0) > 0, "Cobblemon recipes should be loaded");
		helper.assertTrue(failures.isEmpty(), failures.size() + " recipes cannot be crafted, see the log: " + failures);
		helper.succeed();
	}

	/** Otherwise something a player just made would be refused as an ingredient, as if it held a player's belongings. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void noRecipeMakesAProtectedIngredient(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		List<RecipeHolder<CraftingRecipe>> crafting = level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING);
		int withData = 0;
		List<String> affected = new ArrayList<>();
		for (RecipeHolder<?> maker : level.getRecipeManager().getRecipes()) {
			ItemStack made = maker.value().getResultItem(level.registryAccess());
			if (made.isEmpty() || made.getComponentsPatch().isEmpty()) {
				continue;
			}
			withData++;
			for (RecipeHolder<CraftingRecipe> user : crafting) {
				if (CraftPlanner.preview(user.value(), List.of(made)).stream().anyMatch(cell -> !cell.kept().isEmpty())) {
					affected.add(maker.id() + " -> " + user.id() + " " + made.getComponentsPatch());
				}
			}
		}
		ConsoleCrafting.LOGGER.info("Recipes whose result carries data: {}, protected from use in another recipe: {}", withData, affected);
		helper.assertTrue(affected.isEmpty(), "these results are never used by the recipes that need them: " + affected);
		helper.succeed();
	}
}
