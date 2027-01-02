package io.github.sonofvader12.consolecrafting.tabs;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.github.sonofvader12.consolecrafting.craft.CraftPlanner;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

/** Turns a layout and the loaded recipes into the tabs to show. */
public final class TabResolver {
	private TabResolver() {
	}

	/** @param modNames gives the display name for a recipe namespace */
	public static ResolvedTabs resolve(TabLayout layout, Collection<RecipeHolder<CraftingRecipe>> recipes,
			HolderLookup.Provider registries, UnaryOperator<String> modNames) {
		Map<Item, List<ResolvedTabs.Variant>> variantsByItem = variantsByItem(recipes, registries);
		Set<Item> listed = new HashSet<>();
		List<ResolvedTabs.Tab> tabs = new ArrayList<>();

		List<TabDefinition> ordered = layout.tabs().stream()
				.sorted(TabLayout.ORDER)
				.toList();
		for (TabDefinition tab : ordered) {
			List<ResolvedTabs.Slot> slots = new ArrayList<>();
			for (List<ResourceLocation> group : tab.groups()) {
				List<ResolvedTabs.Variant> variants = new ArrayList<>();
				for (ResourceLocation itemId : new LinkedHashSet<>(group)) {
					Item item = BuiltInRegistries.ITEM.getOptional(itemId).orElse(null);
					List<ResolvedTabs.Variant> found = variantsByItem.get(item);
					if (found == null) {
						ConsoleCrafting.LOGGER.debug("Tab {} lists {}, which has no crafting recipe here", tab.id(), itemId);
						continue;
					}
					// Favorites only repeats recipes, so each keeps its regular place as well.
					if (!tab.id().equals(Favorites.TAB_ID)) {
						listed.add(item);
					}
					variants.addAll(found);
				}
				if (!variants.isEmpty()) {
					slots.add(new ResolvedTabs.Slot(List.copyOf(variants)));
				}
			}
			if (!slots.isEmpty()) {
				ItemStack icon = BuiltInRegistries.ITEM.getOptional(tab.icon()).map(ItemStack::new)
						.orElseGet(() -> firstResult(slots));
				tabs.add(new ResolvedTabs.Tab(tab.id(), tab.name(), icon, false, List.copyOf(slots)));
			}
		}

		variantsByItem.keySet().removeAll(listed);
		tabs.addAll(automaticTabs(variantsByItem, modNames));
		return new ResolvedTabs(List.copyOf(tabs));
	}

	/**
	 * The recipes to give {@link #resolve} for a screen with a smaller grid, such as {@link CraftPlanner#INVENTORY_GRID}.
	 * Filtering them first is what makes tabs, variants and automatic tabs leave out the rest. The tab editor must not
	 * use this: it shows every recipe.
	 */
	public static List<RecipeHolder<CraftingRecipe>> recipesThatFit(Collection<RecipeHolder<CraftingRecipe>> recipes, int gridSize) {
		return recipes.stream().filter(holder -> CraftPlanner.fits(holder.value(), gridSize)).toList();
	}

	/** The items that a tab can show here. {@link #resolve} leaves out any others that a tab lists. */
	public static Set<ResourceLocation> craftableItems(Collection<RecipeHolder<CraftingRecipe>> recipes, HolderLookup.Provider registries) {
		return variantsByItem(recipes, registries).keySet().stream().map(BuiltInRegistries.ITEM::getKey).collect(Collectors.toSet());
	}

	public static String modName(String namespace) {
		return FabricLoader.getInstance().getModContainer(namespace)
				.map(mod -> mod.getMetadata().getName())
				.orElse(namespace);
	}

	private static Map<Item, List<ResolvedTabs.Variant>> variantsByItem(Collection<RecipeHolder<CraftingRecipe>> recipes,
			HolderLookup.Provider registries) {
		Map<Item, List<ResolvedTabs.Variant>> variants = new LinkedHashMap<>();
		recipes.stream().sorted(Comparator.comparing(RecipeHolder::id)).forEach(holder -> {
			if (holder.value().isSpecial()) {
				return;
			}
			ItemStack result = holder.value().getResultItem(registries);
			if (result.isEmpty()) {
				ConsoleCrafting.LOGGER.debug("Recipe {} has no fixed result, so no tab shows it", holder.id());
				return;
			}
			variants.computeIfAbsent(result.getItem(), item -> new ArrayList<>())
					.add(new ResolvedTabs.Variant(holder.id(), result));
		});
		return variants;
	}

	/** The namespace is the recipe's, so one item can land in two tabs if two mods add a recipe for it. */
	private static List<ResolvedTabs.Tab> automaticTabs(Map<Item, List<ResolvedTabs.Variant>> unlisted, UnaryOperator<String> modNames) {
		Map<String, List<ResolvedTabs.Slot>> slotsByNamespace = new TreeMap<>();
		unlisted.entrySet().stream()
				// Registry order keeps related items together, as in the creative menu.
				.sorted(Comparator.comparingInt(entry -> BuiltInRegistries.ITEM.getId(entry.getKey())))
				.forEach(entry -> {
					Map<String, List<ResolvedTabs.Variant>> byNamespace = new TreeMap<>();
					for (ResolvedTabs.Variant variant : entry.getValue()) {
						byNamespace.computeIfAbsent(variant.recipeId().getNamespace(), namespace -> new ArrayList<>()).add(variant);
					}
					byNamespace.forEach((namespace, variants) -> slotsByNamespace
							.computeIfAbsent(namespace, key -> new ArrayList<>())
							.add(new ResolvedTabs.Slot(List.copyOf(variants))));
				});

		List<ResolvedTabs.Tab> tabs = new ArrayList<>();
		slotsByNamespace.forEach((namespace, slots) -> tabs.add(new ResolvedTabs.Tab(
				"auto:" + namespace, modNames.apply(namespace), firstResult(slots), true, List.copyOf(slots))));
		return tabs;
	}

	private static ItemStack firstResult(List<ResolvedTabs.Slot> slots) {
		return slots.getFirst().variants().getFirst().result().copyWithCount(1);
	}
}
