package io.github.sonofvader12.consolecrafting.craft;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.entity.PotDecorations;

/** Chooses which inventory slot supplies each ingredient. */
final class IngredientMatcher {
	static final int UNASSIGNED = -1;

	/** Vanilla components that hold free-form data: an entity in a bucket or spawn egg, or whatever a mod or datapack put there. */
	private static final List<DataComponentType<CustomData>> DATA_TAGS =
			List.of(DataComponents.CUSTOM_DATA, DataComponents.ENTITY_DATA, DataComponents.BUCKET_ENTITY_DATA);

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
	 * never sees which stack is picked and must not lose anything stored in it to a craft.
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
				&& !stack.has(DataComponents.BLOCK_ENTITY_DATA)
				&& stack.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY).isEmpty()
				&& stack.getOrDefault(DataComponents.POT_DECORATIONS, PotDecorations.EMPTY).equals(PotDecorations.EMPTY)
				&& stack.getOrDefault(DataComponents.WRITABLE_BOOK_CONTENT, WritableBookContent.EMPTY).pages().isEmpty()
				&& !stack.has(DataComponents.WRITTEN_BOOK_CONTENT)
				// A lodestone compass is the same item as a plain one, which vanilla recipes do use.
				&& !stack.has(DataComponents.LODESTONE_TRACKER)
				&& !hasCustomData(stack.getComponentsPatch());
	}

	/**
	 * Whether a stack differs from a new one in a way this mod cannot interpret, such as a modded backpack's contents.
	 * A patch lists only the differences, so data that every copy of an item has does not count.
	 */
	private static boolean hasCustomData(DataComponentPatch patch) {
		for (DataComponentType<CustomData> type : DATA_TAGS) {
			Optional<? extends CustomData> data = patch.get(type);
			if (data != null && data.isPresent() && !data.get().isEmpty()) {
				return true;
			}
		}
		for (Map.Entry<DataComponentType<?>, Optional<?>> change : patch.entrySet()) {
			ResourceLocation id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(change.getKey());
			if (id == null || !id.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE)) {
				return true;
			}
		}
		return false;
	}

	/** @return a stack that would do as {@code ingredient} but is never used, or empty if there is none */
	static ItemStack findProtected(Ingredient ingredient, List<ItemStack> slots) {
		return slots.stream()
				.filter(stack -> !stack.isEmpty() && !isUsable(stack) && ingredient.test(stack))
				.findFirst().orElse(ItemStack.EMPTY);
	}
}
