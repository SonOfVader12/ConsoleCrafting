package io.github.sonofvader12.consolecrafting.gametest;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.github.sonofvader12.consolecrafting.craft.CraftPlanner;
import io.github.sonofvader12.consolecrafting.craft.CraftRequestHandler;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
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

			CraftPlanner.Outcome outcome = CraftPlanner.plan(recipe, CraftPlanner.TABLE_GRID, slots, level, level.registryAccess());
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

	/** Crafts for real, unlike the sweep above, so that the items can be counted. Skips only the network and its limit. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void withoutATableExactlyTheRecipesThatFitCanBeCrafted(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		Map<String, Integer> crafted = new TreeMap<>();
		Map<String, Integer> refused = new TreeMap<>();
		List<String> failures = new ArrayList<>();

		CraftRequestGameTest.withPlayer(helper, (player, channel) -> {
			for (RecipeHolder<CraftingRecipe> holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
				CraftingRecipe recipe = holder.value();
				if (recipe.isSpecial()) {
					continue;
				}
				String problem = craftWithoutTable(helper, player, holder);
				if (problem != null) {
					failures.add(holder.id() + ": " + problem);
				} else {
					(recipe.canCraftInDimensions(2, 2) ? crafted : refused).merge(holder.id().getNamespace(), 1, Integer::sum);
				}
				// Nobody reads these, and there is a lot for every recipe.
				channel.releaseOutbound();
			}
		});

		ConsoleCrafting.LOGGER.info("Recipe sweep without a table: crafted {}, refused {}, failures {}", crafted, refused, failures);
		for (String namespace : List.of("minecraft", "cobblemon")) {
			helper.assertTrue(crafted.containsKey(namespace) && refused.containsKey(namespace), "both cases should be covered for " + namespace);
		}
		helper.assertTrue(failures.isEmpty(), failures.size() + " recipes behave wrongly, see the log: " + failures);
		helper.succeed();
	}

	/** @return what went wrong, or null */
	private static String craftWithoutTable(GameTestHelper helper, ServerPlayer player, RecipeHolder<CraftingRecipe> holder) {
		CraftingRecipe recipe = holder.value();
		List<ItemStack> leftovers = new ArrayList<>();
		player.getInventory().clearContent();
		int slot = 0;
		for (Ingredient ingredient : recipe.getIngredients()) {
			if (ingredient.getItems().length > 0) {
				ItemStack stack = ingredient.getItems()[0].copyWithCount(1);
				leftovers.add(stack.getRecipeRemainder());
				player.getInventory().items.set(slot++, stack);
			}
		}
		// What the recipe says of itself. If a mod's recipe is wrong about that, this test should tell.
		boolean fits = recipe.canCraftInDimensions(2, 2);
		if (fits != CraftPlanner.fits(recipe, CraftPlanner.INVENTORY_GRID)) {
			return "the recipe and CraftPlanner.fits disagree";
		}

		Map<Item, Integer> expected;
		if (fits) {
			leftovers.add(recipe.getResultItem(player.registryAccess()));
			expected = CraftRequestGameTest.count(leftovers);
		} else {
			expected = CraftRequestGameTest.count(player.getInventory().items);
		}
		CraftStatus status = CraftRequestHandler.handleFromInventory(player, holder.id());
		if (status != (fits ? CraftStatus.CRAFTED : CraftStatus.NO_CRAFTING_TABLE)) {
			return status.toString();
		}
		Map<Item, Integer> after = InventoryCraftGameTest.everything(helper, player);
		return after.equals(expected) ? null : "expected " + expected + " but was " + after;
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
				if (CraftPlanner.preview(user.value(), CraftPlanner.TABLE_GRID, List.of(made)).stream().anyMatch(cell -> !cell.kept().isEmpty())) {
					affected.add(maker.id() + " -> " + user.id() + " " + made.getComponentsPatch());
				}
			}
		}
		ConsoleCrafting.LOGGER.info("Recipes whose result carries data: {}, protected from use in another recipe: {}", withData, affected);
		helper.assertTrue(affected.isEmpty(), "these results are never used by the recipes that need them: " + affected);
		helper.succeed();
	}
}
