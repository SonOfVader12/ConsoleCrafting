package io.github.sonofvader12.consolecrafting.craft;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;

/**
 * One fully checked craft, valid only for the inventory it was planned against. Nothing has been changed yet.
 *
 * @param input     the grid as the recipe saw it, one item per filled slot
 * @param consumed  how many items to take from each inventory slot
 * @param result    the crafted stack
 * @param leftovers buckets, bottles and similar, to be given back
 */
public record CraftPlan(CraftingInput input, int[] consumed, ItemStack result, List<ItemStack> leftovers) {
	/**
	 * Takes the ingredients and adds the result and leftovers.
	 *
	 * @param onCrafted runs on the result before it is stored, because item callbacks may modify the stack
	 * @return stacks that did not fit, which the caller must hand over some other way
	 */
	public List<ItemStack> applyTo(List<ItemStack> slots, Consumer<ItemStack> onCrafted) {
		consumeFrom(slots);

		ItemStack crafted = result.copy();
		onCrafted.accept(crafted);

		List<ItemStack> overflow = new ArrayList<>();
		addOrOverflow(slots, crafted, overflow);
		for (ItemStack leftover : leftovers) {
			addOrOverflow(slots, leftover.copy(), overflow);
		}
		return overflow;
	}

	boolean resultFits(List<ItemStack> slots) {
		List<ItemStack> simulated = new ArrayList<>(slots.size());
		for (ItemStack stack : slots) {
			simulated.add(stack.copy());
		}
		consumeFrom(simulated);

		ItemStack remaining = result.copy();
		insert(simulated, remaining);
		return remaining.isEmpty();
	}

	private void consumeFrom(List<ItemStack> slots) {
		for (int slot = 0; slot < consumed.length; slot++) {
			if (consumed[slot] > 0) {
				ItemStack stack = slots.get(slot);
				stack.shrink(consumed[slot]);
				if (stack.isEmpty()) {
					slots.set(slot, ItemStack.EMPTY);
				}
			}
		}
	}

	private static void addOrOverflow(List<ItemStack> slots, ItemStack stack, List<ItemStack> overflow) {
		insert(slots, stack);
		if (!stack.isEmpty()) {
			overflow.add(stack);
		}
	}

	/**
	 * Moves as much of {@code stack} as fits into {@code slots}, shrinking it by that amount.
	 * Inventory.add is not used because it silently deletes what does not fit for creative players.
	 */
	private static void insert(List<ItemStack> slots, ItemStack stack) {
		for (ItemStack existing : slots) {
			if (stack.isEmpty()) {
				return;
			}
			if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, stack)) {
				int moved = Math.min(stack.getCount(), existing.getMaxStackSize() - existing.getCount());
				if (moved > 0) {
					existing.grow(moved);
					stack.shrink(moved);
				}
			}
		}
		for (int slot = 0; slot < slots.size() && !stack.isEmpty(); slot++) {
			if (slots.get(slot).isEmpty()) {
				slots.set(slot, stack.split(stack.getMaxStackSize()));
			}
		}
	}
}
