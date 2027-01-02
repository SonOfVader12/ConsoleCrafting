package io.github.sonofvader12.consolecrafting.craft;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameRules;

/** Decides and performs crafts. The recipe ID is the only client input; everything else is server state. */
public final class CraftRequestHandler {
	private CraftRequestHandler() {
	}

	/** Crafts at the open crafting table. Must run on the server thread. Performs at most one craft. */
	public static CraftStatus handle(ServerPlayer player, ResourceLocation recipeId) {
		boolean atTable = player.containerMenu instanceof CraftingMenu menu && menu.stillValid(player);
		return craft(player, recipeId, CraftPlanner.TABLE_GRID, atTable);
	}

	/**
	 * Crafts without a table, so only what fits the inventory's grid, and only while no container is open. Must run on
	 * the server thread. Performs at most one craft.
	 *
	 * <p>That grid itself stays out of it: whatever lies there or on the cursor is neither used nor moved.
	 */
	public static CraftStatus handleFromInventory(ServerPlayer player, ResourceLocation recipeId) {
		return craft(player, recipeId, CraftPlanner.INVENTORY_GRID, player.containerMenu == player.inventoryMenu);
	}

	private static CraftStatus craft(ServerPlayer player, ResourceLocation recipeId, int gridSize, boolean hasGrid) {
		player.resetLastActionTime();
		if (!player.isAlive() || player.isSpectator()) {
			return CraftStatus.PLAYER_CANNOT_CRAFT;
		}
		if (!hasGrid) {
			return CraftStatus.NO_CRAFTING_TABLE;
		}

		AbstractContainerMenu menu = player.containerMenu;
		ServerLevel level = player.serverLevel();
		RecipeHolder<?> holder = level.getRecipeManager().byKey(recipeId).orElse(null);
		if (holder == null || !(holder.value() instanceof CraftingRecipe recipe)) {
			return CraftStatus.UNKNOWN_RECIPE;
		}
		if (recipe.isSpecial()) {
			return CraftStatus.UNSUPPORTED_RECIPE;
		}
		if (gridSize < CraftPlanner.TABLE_GRID && !CraftPlanner.fits(recipe, gridSize)) {
			return CraftStatus.NO_CRAFTING_TABLE;
		}
		if (level.getGameRules().getBoolean(GameRules.RULE_LIMITED_CRAFTING) && !player.getRecipeBook().contains(holder)) {
			return CraftStatus.RECIPE_LOCKED;
		}

		Inventory inventory = player.getInventory();
		CraftPlanner.Outcome outcome = CraftPlanner.plan(recipe, gridSize, inventory.items, level, level.registryAccess());
		if (outcome.status() != CraftStatus.CRAFTED) {
			return outcome.status();
		}
		CraftPlan plan = outcome.plan();
		if (!plan.result().isItemEnabled(level.enabledFeatures())) {
			return CraftStatus.DISABLED_ITEM;
		}

		List<ItemStack> overflow = plan.applyTo(inventory.items,
				crafted -> crafted.onCraftedBy(level, player, crafted.getCount()));
		inventory.setChanged();
		for (ItemStack stack : overflow) {
			player.drop(stack, false);
		}

		// After the items are settled, because advancement rewards may touch the inventory.
		player.triggerRecipeCrafted(holder, plan.input().items());
		player.awardRecipes(List.of(holder));
		menu.broadcastChanges();
		return CraftStatus.CRAFTED;
	}
}
