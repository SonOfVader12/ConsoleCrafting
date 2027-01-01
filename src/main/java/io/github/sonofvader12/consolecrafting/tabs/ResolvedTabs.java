package io.github.sonofvader12.consolecrafting.tabs;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** The tabs to show, in order, with only recipes that are really loaded. Nothing in here is empty. */
public record ResolvedTabs(List<Tab> tabs) {
	public static final ResolvedTabs EMPTY = new ResolvedTabs(List.of());

	/** @param automatic true if this tab collects the recipes of one mod that no configured tab lists */
	public record Tab(String id, String name, ItemStack icon, boolean automatic, List<Slot> slots) {
	}

	/** One place in the recipe row, whose variants the player scrolls through. */
	public record Slot(List<Variant> variants) {
	}

	/** @param result for display only and not to be modified; the server decides what a craft gives */
	public record Variant(ResourceLocation recipeId, ItemStack result) {
	}

	/** Recipes in either the automatic or the configured tabs, each counted once. */
	public Set<ResourceLocation> recipeIds(boolean automatic) {
		return tabs.stream()
				.filter(tab -> tab.automatic() == automatic)
				.flatMap(tab -> tab.slots().stream())
				.flatMap(slot -> slot.variants().stream())
				.map(Variant::recipeId)
				.collect(Collectors.toSet());
	}

	/** One line for the log. */
	public String summary() {
		long automaticTabs = tabs.stream().filter(Tab::automatic).count();
		return (tabs.size() - automaticTabs) + " configured tabs with " + recipeIds(false).size() + " recipes, "
				+ automaticTabs + " automatic tabs with " + recipeIds(true).size() + " recipes";
	}
}
