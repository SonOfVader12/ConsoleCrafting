package io.github.sonofvader12.consolecrafting.craft;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/** Chooses which inventory slot supplies each ingredient. */
final class IngredientMatcher {
	static final int UNASSIGNED = -1;

	private final List<Ingredient> ingredients;
	private final List<ItemStack> slots;
	private final int[] slotOrder;
	private final int[] slotFor;
	private final int[] taken;

	private IngredientMatcher(List<Ingredient> ingredients, List<ItemStack> slots) {
		this.ingredients = ingredients;
		this.slots = slots;
		// Smallest stacks first, so a nearly full inventory is more likely to gain a free slot for the result.
		this.slotOrder = IntStream.range(0, slots.size())
				.filter(slot -> isUsable(slots.get(slot)))
				.boxed()
				.sorted(Comparator.comparingInt(slot -> slots.get(slot).getCount()))
				.mapToInt(Integer::intValue)
				.toArray();
		this.slotFor = new int[ingredients.size()];
		this.taken = new int[slots.size()];
		Arrays.fill(slotFor, UNASSIGNED);
	}

	/**
	 * Bipartite matching with augmenting paths: an ingredient may push an earlier one to another slot, so a
	 * solution is found whenever one exists.
	 *
	 * @return the slot index for each ingredient, or null if they cannot all be supplied
	 */
	static int[] match(List<Ingredient> ingredients, List<ItemStack> slots) {
		int[] slotFor = matchAsManyAsPossible(ingredients, slots);
		return Arrays.stream(slotFor).anyMatch(slot -> slot == UNASSIGNED) ? null : slotFor;
	}

	/** @return the slot index for each ingredient, or {@link #UNASSIGNED} for those that cannot be supplied */
	static int[] matchAsManyAsPossible(List<Ingredient> ingredients, List<ItemStack> slots) {
		IngredientMatcher matcher = new IngredientMatcher(ingredients, slots);
		for (int ingredient = 0; ingredient < ingredients.size(); ingredient++) {
			matcher.assign(ingredient, new boolean[slots.size()]);
		}
		return matcher.slotFor;
	}

	private boolean assign(int ingredient, boolean[] visited) {
		for (int slot : slotOrder) {
			if (visited[slot] || !ingredients.get(ingredient).test(slots.get(slot))) {
				continue;
			}
			visited[slot] = true;
			if (taken[slot] < slots.get(slot).getCount() || moveOneElsewhere(slot, visited)) {
				taken[slot]++;
				slotFor[ingredient] = slot;
				return true;
			}
		}
		return false;
	}

	private boolean moveOneElsewhere(int slot, boolean[] visited) {
		for (int other = 0; other < slotFor.length; other++) {
			if (slotFor[other] == slot && assign(other, visited)) {
				taken[slot]--;
				return true;
			}
		}
		return false;
	}

	/**
	 * The first three checks are the ones vanilla's recipe book makes. The rest go further, because the player
	 * never sees which stack is picked and must not lose contents or stored enchantments to a craft.
	 */
	static boolean isUsable(ItemStack stack) {
		return !stack.isEmpty()
				&& !stack.isDamaged()
				&& !stack.isEnchanted()
				&& !stack.has(DataComponents.CUSTOM_NAME)
				&& stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty()
				&& stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().findAny().isEmpty()
				&& stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).isEmpty()
				&& stack.getOrDefault(DataComponents.BEES, List.of()).isEmpty()
				&& !stack.has(DataComponents.CONTAINER_LOOT)
				&& !stack.has(DataComponents.BLOCK_ENTITY_DATA);
	}
}
