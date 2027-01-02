package io.github.sonofvader12.consolecrafting.gametest;

import com.mojang.authlib.GameProfile;
import io.github.sonofvader12.consolecrafting.craft.CraftPlanner;
import io.github.sonofvader12.consolecrafting.craft.CraftStatus;
import io.github.sonofvader12.consolecrafting.network.CraftRequestPayload;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Sends requests through the player's real packet listener, so receiver registration and the handler are both covered. */
public class CraftRequestGameTest implements FabricGameTest {
	static final BlockPos TABLE = new BlockPos(4, 1, 4);
	static final ResourceLocation STICK = ResourceLocation.withDefaultNamespace("stick");

	@GameTest(template = EMPTY_STRUCTURE)
	public void craftsSticksWithVanillaSideEffects(GameTestHelper helper) {
		atTable(helper, player -> {
			give(player, 0, Items.OAK_PLANKS, 3);
			request(player, STICK);
			assertItems(helper, player, Map.of(Items.OAK_PLANKS, 1, Items.STICK, 4));
			assertSame(helper, 4, player.getStats().getValue(Stats.ITEM_CRAFTED.get(Items.STICK)), "sticks crafted stat");
			helper.assertTrue(player.getRecipeBook().contains(STICK), "recipe should be unlocked by crafting it");
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void repeatedRequestsStopWhenIngredientsRunOut(GameTestHelper helper) {
		atTable(helper, player -> {
			give(player, 0, Items.OAK_PLANKS, 5);
			give(player, 20, Items.BIRCH_PLANKS, 6);
			for (int i = 0; i < 50; i++) {
				request(player, STICK);
			}
			Map<Item, Integer> after = count(player.getInventory().items);
			assertSame(helper, 20, after.get(Items.STICK), "sticks");
			assertSame(helper, 1, after.getOrDefault(Items.OAK_PLANKS, 0) + after.getOrDefault(Items.BIRCH_PLANKS, 0), "planks left");
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void rejectsWithoutAnOpenTable(GameTestHelper helper) {
		atTable(helper, player -> {
			player.closeContainer();
			assertStickRejected(helper, player);
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void rejectsWhenTableIsGoneOrFarAway(GameTestHelper helper) {
		atTable(helper, player -> {
			helper.setBlock(TABLE, Blocks.AIR);
			assertStickRejected(helper, player);
		});
		atTable(helper, player -> {
			player.setPos(player.position().add(0, 40, 0));
			assertStickRejected(helper, player);
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void rejectsSpectatorsAndTheDead(GameTestHelper helper) {
		atTable(helper, player -> {
			player.setGameMode(GameType.SPECTATOR);
			openTable(helper, player);
			assertStickRejected(helper, player);
		});
		atTable(helper, player -> {
			player.setHealth(0);
			assertStickRejected(helper, player);
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void rejectsUnknownFurnaceAndSpecialRecipes(GameTestHelper helper) {
		atTable(helper, player -> {
			give(player, 0, Items.RAW_IRON, 8);
			give(player, 1, Items.PAPER, 8);
			give(player, 2, Items.GUNPOWDER, 8);
			Map<Item, Integer> before = count(player.getInventory().items);
			for (String name : List.of("iron_ingot_from_smelting_raw_iron", "firework_rocket")) {
				ResourceLocation id = ResourceLocation.withDefaultNamespace(name);
				helper.assertTrue(helper.getLevel().getRecipeManager().byKey(id).isPresent(), "test needs a real recipe: " + id);
				request(player, id);
			}
			request(player, ResourceLocation.fromNamespaceAndPath("consolecrafting", "no_such_recipe"));
			assertItems(helper, player, before);
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void limitedCraftingNeedsTheRecipeUnlocked(GameTestHelper helper) {
		atTable(helper, player -> {
			MinecraftServer server = helper.getLevel().getServer();
			GameRules.BooleanValue rule = helper.getLevel().getGameRules().getRule(GameRules.RULE_LIMITED_CRAFTING);
			boolean original = rule.get();
			rule.set(true, server);
			try {
				player.resetRecipes(List.of(helper.getLevel().getRecipeManager().byKey(STICK).orElseThrow()));
				assertStickRejected(helper, player);
				player.awardRecipesByKey(List.of(STICK));
				request(player, STICK);
				assertItems(helper, player, Map.of(Items.OAK_PLANKS, 6, Items.STICK, 4));
			} finally {
				rule.set(original, server);
			}
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void ignoresOffhandAndCraftingGrid(GameTestHelper helper) {
		atTable(helper, player -> {
			player.getInventory().offhand.set(0, new ItemStack(Items.OAK_PLANKS, 8));
			player.containerMenu.getSlot(1).set(new ItemStack(Items.OAK_PLANKS, 8));
			request(player, STICK);
			assertItems(helper, player, Map.of());
			assertSame(helper, 8, player.getInventory().offhand.get(0).getCount(), "offhand planks");
			assertSame(helper, 8, player.containerMenu.getSlot(1).getItem().getCount(), "grid planks");
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void fullInventoryRejectsAndKeepsEverything(GameTestHelper helper) {
		atTable(helper, player -> {
			fill(player);
			give(player, 0, Items.OAK_PLANKS, 3);
			Map<Item, Integer> before = count(player.getInventory().items);
			request(player, STICK);
			assertItems(helper, player, before);
			assertSame(helper, Map.of(), count(takeDrops(helper, player)), "dropped items");
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void cakeReturnsBuckets(GameTestHelper helper) {
		atTable(helper, player -> {
			for (int slot = 0; slot < 3; slot++) {
				give(player, slot, Items.MILK_BUCKET, 1);
			}
			give(player, 3, Items.SUGAR, 2);
			give(player, 4, Items.EGG, 1);
			give(player, 5, Items.WHEAT, 3);
			request(player, ResourceLocation.withDefaultNamespace("cake"));
			assertItems(helper, player, Map.of(Items.CAKE, 1, Items.BUCKET, 3));
		});
		helper.succeed();
	}

	/** Creative too, because vanilla's Inventory.add deletes overflow for creative players. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void leftoversWithoutRoomAreDropped(GameTestHelper helper) {
		for (GameType mode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
			atTable(helper, player -> {
				player.setGameMode(mode);
				fill(player);
				give(player, 0, Items.HONEY_BOTTLE, 6);
				give(player, 1, Items.HONEY_BLOCK, 1);
				request(player, ResourceLocation.withDefaultNamespace("honey_block"));
				assertItems(helper, player, Map.of(Items.HONEY_BOTTLE, 2, Items.HONEY_BLOCK, 2, Items.DIRT, 34 * 64));
				assertSame(helper, Map.of(Items.GLASS_BOTTLE, 4), count(takeDrops(helper, player)), "dropped items");
			});
		}
		helper.succeed();
	}

	/** The limits are CraftLimits.REQUEST_BURST and REQUESTS_PER_SECOND, far below what a flood asks for. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void floodCraftsNoMoreThanAllowedAndLosesNothing(GameTestHelper helper) {
		atTable(helper, player -> {
			for (int slot = 0; slot < 20; slot++) {
				give(player, slot, Items.OAK_PLANKS, 64);
			}
			long start = System.nanoTime();
			for (int i = 0; i < 5000; i++) {
				request(player, STICK);
			}
			double seconds = (System.nanoTime() - start) / 1e9;

			Map<Item, Integer> after = count(player.getInventory().items);
			int crafts = after.getOrDefault(Items.STICK, 0) / 4;
			helper.assertTrue(crafts >= 200 && crafts <= 201 + 40 * seconds, crafts + " crafts in " + seconds + " seconds");
			assertSame(helper, Map.of(Items.OAK_PLANKS, 20 * 64 - 2 * crafts, Items.STICK, 4 * crafts), after, "main inventory");
			assertSame(helper, Map.of(), count(takeDrops(helper, player)), "dropped items");
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void containersWithContentsAreNeverConsumed(GameTestHelper helper) {
		atTable(helper, player -> {
			ItemStack moddedChest = new ItemStack(Items.CHEST);
			moddedChest.set(ModdedTestItems.CONTENTS, "64 diamonds");
			ItemStack filledChest = new ItemStack(Items.CHEST);
			filledChest.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 64))));
			player.getInventory().items.set(0, moddedChest.copy());
			player.getInventory().items.set(1, filledChest.copy());
			give(player, 2, Items.IRON_INGOT, 20);

			ResourceLocation hopper = ResourceLocation.withDefaultNamespace("hopper");
			request(player, hopper);
			assertItems(helper, player, Map.of(Items.CHEST, 2, Items.IRON_INGOT, 20));

			give(player, 3, Items.CHEST, 1);
			request(player, hopper);
			request(player, hopper);
			assertItems(helper, player, Map.of(Items.CHEST, 2, Items.IRON_INGOT, 15, Items.HOPPER, 1));
			helper.assertTrue(ItemStack.matches(moddedChest, player.getInventory().items.get(0)), "modded chest should be untouched");
			helper.assertTrue(ItemStack.matches(filledChest, player.getInventory().items.get(1)), "filled chest should be untouched");
		});
		helper.succeed();
	}

	/** An item that always has a modded component is usable until that component changes. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void moddedDataCountsOnlyWhenItDiffersFromTheDefault(GameTestHelper helper) {
		ItemStack fresh = new ItemStack(ModdedTestItems.BACKPACK);
		ItemStack filled = fresh.copy();
		filled.set(ModdedTestItems.CONTENTS, "64 diamonds");
		ItemStack emptiedAgain = filled.copy();
		emptiedAgain.set(ModdedTestItems.CONTENTS, "");
		ItemStack removed = fresh.copy();
		removed.remove(ModdedTestItems.CONTENTS);

		CraftingRecipe recipe = new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.LEATHER),
				NonNullList.of(Ingredient.EMPTY, Ingredient.of(ModdedTestItems.BACKPACK)));
		Map.of(fresh, CraftStatus.CRAFTED, emptiedAgain, CraftStatus.CRAFTED,
				filled, CraftStatus.MISSING_INGREDIENTS, removed, CraftStatus.MISSING_INGREDIENTS).forEach((stack, expected) ->
				assertSame(helper, expected, CraftPlanner.plan(recipe, CraftPlanner.TABLE_GRID, NonNullList.of(ItemStack.EMPTY, stack), helper.getLevel(),
						helper.getLevel().registryAccess()).status(), stack.getComponentsPatch().toString()));
		helper.succeed();
	}

	private static void atTable(GameTestHelper helper, Consumer<ServerPlayer> test) {
		helper.setBlock(TABLE, Blocks.CRAFTING_TABLE);
		withPlayer(helper, (player, channel) -> {
			openTable(helper, player);
			test.accept(player);
		});
	}

	/** Nothing is open yet. The channel holds the packets that the player was sent. */
	static void withPlayer(GameTestHelper helper, BiConsumer<ServerPlayer, EmbeddedChannel> test) {
		MinecraftServer server = helper.getLevel().getServer();

		// Not makeMockServerPlayerInLevel: that player always claims to be creative and never a spectator.
		GameProfile profile = new GameProfile(UUID.randomUUID(), "crafter");
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
		ServerPlayer player = new ServerPlayer(server, helper.getLevel(), profile, cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		EmbeddedChannel channel = new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		try {
			player.setGameMode(GameType.SURVIVAL);
			player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(TABLE.east())));
			test.accept(player, channel);
		} finally {
			server.getPlayerList().remove(player);
		}
	}

	static void openTable(GameTestHelper helper, ServerPlayer player) {
		BlockPos pos = helper.absolutePos(TABLE);
		player.openMenu(helper.getLevel().getBlockState(pos).getMenuProvider(helper.getLevel(), pos));
		helper.assertTrue(player.containerMenu instanceof CraftingMenu menu && menu.stillValid(player), "table should be open");
	}

	static void request(ServerPlayer player, ResourceLocation recipe) {
		player.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(new CraftRequestPayload(recipe)));
	}

	private static void assertStickRejected(GameTestHelper helper, ServerPlayer player) {
		give(player, 0, Items.OAK_PLANKS, 8);
		request(player, STICK);
		assertItems(helper, player, Map.of(Items.OAK_PLANKS, 8));
	}

	static void give(ServerPlayer player, int slot, Item item, int count) {
		player.getInventory().items.set(slot, new ItemStack(item, count));
	}

	static void fill(ServerPlayer player) {
		for (int slot = 0; slot < player.getInventory().items.size(); slot++) {
			give(player, slot, Items.DIRT, 64);
		}
	}

	static List<ItemStack> takeDrops(GameTestHelper helper, ServerPlayer player) {
		List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, AABB.ofSize(player.position(), 6, 6, 6));
		List<ItemStack> stacks = drops.stream().map(drop -> drop.getItem().copy()).toList();
		drops.forEach(ItemEntity::discard);
		return stacks;
	}

	private static void assertItems(GameTestHelper helper, ServerPlayer player, Map<Item, Integer> expected) {
		assertSame(helper, expected, count(player.getInventory().items), "main inventory");
	}

	static void assertSame(GameTestHelper helper, Object expected, Object actual, String what) {
		helper.assertTrue(expected.equals(actual), what + ": expected " + expected + " but was " + actual);
	}

	static Map<Item, Integer> count(List<ItemStack> stacks) {
		Map<Item, Integer> counts = new HashMap<>();
		for (ItemStack stack : stacks) {
			if (!stack.isEmpty()) {
				counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
			}
		}
		return counts;
	}
}
