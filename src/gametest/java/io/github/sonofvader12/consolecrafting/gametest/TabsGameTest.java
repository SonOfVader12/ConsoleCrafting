package io.github.sonofvader12.consolecrafting.gametest;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.github.sonofvader12.consolecrafting.network.TabLayoutPayload;
import io.github.sonofvader12.consolecrafting.tabs.ResolvedTabs;
import io.github.sonofvader12.consolecrafting.tabs.TabDefinition;
import io.github.sonofvader12.consolecrafting.tabs.TabFolder;
import io.github.sonofvader12.consolecrafting.tabs.TabLayout;
import io.github.sonofvader12.consolecrafting.tabs.TabResolver;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

/** Checks the built-in tabs against the real recipes, Cobblemon's included. */
public class TabsGameTest implements FabricGameTest {
	@GameTest(template = EMPTY_STRUCTURE)
	public void everyRecipeWithAFixedResultIsInATab(GameTestHelper helper) {
		ResolvedTabs builtIn = resolve(helper, TabFolder.builtIn());
		ResolvedTabs automaticOnly = resolve(helper, TabLayout.EMPTY);
		Set<ResourceLocation> expected = recipes(helper).stream()
				.filter(holder -> !holder.value().isSpecial())
				.map(RecipeHolder::id)
				.collect(Collectors.toSet());

		ConsoleCrafting.LOGGER.info("Built-in tabs: {}", builtIn.summary());
		for (ResolvedTabs.Tab tab : builtIn.tabs()) {
			ConsoleCrafting.LOGGER.info("  {} ({}): {} slots, {} variants", tab.name(), tab.id(), tab.slots().size(),
					tab.slots().stream().mapToInt(slot -> slot.variants().size()).sum());
		}
		ConsoleCrafting.LOGGER.info("Without a layout: {}", automaticOnly.summary());

		Set<ResourceLocation> shown = new TreeSet<>(builtIn.recipeIds(false));
		shown.addAll(builtIn.recipeIds(true));
		helper.assertTrue(shown.equals(expected), "Built-in tabs should show every recipe");
		helper.assertTrue(automaticOnly.recipeIds(true).equals(expected), "Automatic tabs alone should show every recipe");
		helper.assertTrue(automaticOnly.tabs().stream().map(ResolvedTabs.Tab::name).toList().equals(List.of("Cobblemon", "Minecraft")),
				"Automatic tabs should be named after their mods");
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void everyItemInTheBuiltInTabsExistsAndHasARecipe(GameTestHelper helper) {
		Set<ResourceLocation> craftable = recipes(helper).stream()
				.filter(holder -> !holder.value().isSpecial())
				.map(holder -> BuiltInRegistries.ITEM.getKey(holder.value().getResultItem(helper.getLevel().registryAccess()).getItem()))
				.collect(Collectors.toSet());
		TabLayout layout = TabFolder.builtIn();
		List<String> mistakes = new ArrayList<>();
		for (TabDefinition tab : layout.tabs()) {
			if (!BuiltInRegistries.ITEM.containsKey(tab.icon())) {
				mistakes.add(tab.id() + " icon " + tab.icon());
			}
			tab.groups().stream().flatMap(List::stream).filter(item -> !craftable.contains(item))
					.forEach(item -> mistakes.add(tab.id() + " " + item));
		}

		// A broken built-in file would be skipped, so the count catches that.
		helper.assertTrue(layout.tabs().size() == 13, "Expected 13 built-in tabs but loaded " + layout.tabs().size());
		helper.assertTrue(mistakes.isEmpty(), "Not craftable: " + mistakes);
		helper.assertTrue(TabLayoutPayload.sizeProblem(layout).isEmpty(), "The built-in tabs should be small enough to send");
		helper.succeed();
	}

	private static ResolvedTabs resolve(GameTestHelper helper, TabLayout layout) {
		return TabResolver.resolve(layout, recipes(helper), helper.getLevel().registryAccess(), TabResolver::modName);
	}

	private static List<RecipeHolder<CraftingRecipe>> recipes(GameTestHelper helper) {
		return helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING);
	}
}
