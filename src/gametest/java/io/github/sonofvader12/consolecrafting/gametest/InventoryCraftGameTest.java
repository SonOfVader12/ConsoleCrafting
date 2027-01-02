package io.github.sonofvader12.consolecrafting.gametest;

import static io.github.sonofvader12.consolecrafting.gametest.CraftRequestGameTest.STICK;
import static io.github.sonofvader12.consolecrafting.gametest.CraftRequestGameTest.TABLE;
import static io.github.sonofvader12.consolecrafting.gametest.CraftRequestGameTest.assertSame;
import static io.github.sonofvader12.consolecrafting.gametest.CraftRequestGameTest.count;
import static io.github.sonofvader12.consolecrafting.gametest.CraftRequestGameTest.fill;
import static io.github.sonofvader12.consolecrafting.gametest.CraftRequestGameTest.give;
import static io.github.sonofvader12.consolecrafting.gametest.CraftRequestGameTest.openTable;
import static io.github.sonofvader12.consolecrafting.gametest.CraftRequestGameTest.takeDrops;
import static io.github.sonofvader12.consolecrafting.gametest.CraftRequestGameTest.withPlayer;

import io.github.sonofvader12.consolecrafting.craft.CraftRequestHandler;
import io.github.sonofvader12.consolecrafting.craft.CraftStatus;
import io.github.sonofvader12.consolecrafting.network.InventoryCraftRequestPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

/** Crafting without a table. Like CraftRequestGameTest, it sends requests through the player's real packet listener. */
public class InventoryCraftGameTest implements FabricGameTest {
	private static final ResourceLocation HONEY_BLOCK = ResourceLocation.withDefaultNamespace("honey_block");
	private static final ResourceLocation SUGAR = ResourceLocation.withDefaultNamespace("sugar_from_honey_bottle");

	@GameTest(template = EMPTY_STRUCTURE)
	public void craftsSticksWithVanillaSideEffects(GameTestHelper helper) {
		withPlayer(helper, (player, channel) -> {
			give(player, 0, Items.OAK_PLANKS, 3);
			request(player, STICK);
			assertEverything(helper, player, Map.of(Items.OAK_PLANKS, 1, Items.STICK, 4));
			assertSame(helper, 4, player.getStats().getValue(Stats.ITEM_CRAFTED.get(Items.STICK)), "sticks crafted stat");
			helper.assertTrue(player.getRecipeBook().contains(STICK), "recipe should be unlocked by crafting it");
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void takesFromStacksAndAddsToStacks(GameTestHelper helper) {
		withPlayer(helper, (player, channel) -> {
			give(player, 0, Items.OAK_PLANKS, 10);
			give(player, 20, Items.OAK_PLANKS, 5);
			give(player, 3, Items.STICK, 62);
			request(player, STICK);
			assertSlot(helper, player, 0, Items.OAK_PLANKS, 10);
			assertSlot(helper, player, 20, Items.OAK_PLANKS, 3);
			assertSlot(helper, player, 3, Items.STICK, 64);
			assertSlot(helper, player, 1, Items.STICK, 2);
			assertEverything(helper, player, Map.of(Items.OAK_PLANKS, 13, Items.STICK, 66));

			for (int i = 0; i < 50; i++) {
				request(player, STICK);
			}
			assertEverything(helper, player, Map.of(Items.OAK_PLANKS, 1, Items.STICK, 62 + 7 * 4));
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void fullInventoryCraftsOnlyWhenTheIngredientsMakeRoom(GameTestHelper helper) {
		withPlayer(helper, (player, channel) -> {
			fill(player);
			give(player, 0, Items.OAK_PLANKS, 3);
			assertRefused(helper, player, STICK, CraftStatus.NO_ROOM);

			// Only part of the result fits.
			give(player, 1, Items.STICK, 61);
			assertRefused(helper, player, STICK, CraftStatus.NO_ROOM);

			give(player, 1, Items.DIRT, 64);
			give(player, 0, Items.OAK_PLANKS, 2);
			request(player, STICK);
			assertSlot(helper, player, 0, Items.STICK, 4);
			assertEverything(helper, player, Map.of(Items.STICK, 4, Items.DIRT, 35 * 64));
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void leftoversAreGivenBack(GameTestHelper helper) {
		withPlayer(helper, (player, channel) -> {
			give(player, 0, Items.HONEY_BOTTLE, 6);
			request(player, HONEY_BLOCK);
			assertEverything(helper, player, Map.of(Items.HONEY_BOTTLE, 2, Items.HONEY_BLOCK, 1, Items.GLASS_BOTTLE, 4));
			request(player, SUGAR);
			assertEverything(helper, player,
					Map.of(Items.HONEY_BOTTLE, 1, Items.HONEY_BLOCK, 1, Items.GLASS_BOTTLE, 5, Items.SUGAR, 3));
		});
		helper.succeed();
	}

	/** Creative too, because vanilla's Inventory.add deletes overflow for creative players. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void leftoversWithoutRoomAreDropped(GameTestHelper helper) {
		for (GameType mode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
			withPlayer(helper, (player, channel) -> {
				player.setGameMode(mode);
				fill(player);
				give(player, 0, Items.HONEY_BOTTLE, 6);
				give(player, 1, Items.HONEY_BLOCK, 1);
				give(player, 2, Items.GLASS_BOTTLE, 63);
				request(player, HONEY_BLOCK);
				assertSame(helper, Map.of(Items.HONEY_BOTTLE, 2, Items.HONEY_BLOCK, 2, Items.GLASS_BOTTLE, 64, Items.DIRT, 33 * 64),
						count(player.getInventory().items), "main inventory");
				assertSame(helper, Map.of(Items.GLASS_BOTTLE, 3), count(takeDrops(helper, player)), "dropped items");
			});
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void refusesRecipesThatNeedATable(GameTestHelper helper) {
		withPlayer(helper, (player, channel) -> {
			// Before the ingredients are looked at, so the reason is the same with and without them.
			assertRefused(helper, player, ResourceLocation.withDefaultNamespace("chest"), CraftStatus.NO_CRAFTING_TABLE);
			give(player, 0, Items.OAK_PLANKS, 64);
			give(player, 1, Items.WHEAT, 64);
			give(player, 2, Items.COBBLESTONE, 64);
			give(player, 3, Items.STICK, 64);
			for (String name : List.of("chest", "bread", "stone_sword")) {
				assertRefused(helper, player, ResourceLocation.withDefaultNamespace(name), CraftStatus.NO_CRAFTING_TABLE);
			}
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void refusesWhileAnyContainerIsOpen(GameTestHelper helper) {
		for (Block block : List.of(Blocks.CRAFTING_TABLE, Blocks.CHEST, Blocks.ENDER_CHEST, Blocks.FURNACE, Blocks.ANVIL, Blocks.HOPPER,
				Blocks.SHULKER_BOX, Blocks.STONECUTTER)) {
			withPlayer(helper, (player, channel) -> {
				helper.setBlock(TABLE, block);
				if (block == Blocks.CRAFTING_TABLE) {
					openTable(helper, player);
				} else {
					BlockPos pos = helper.absolutePos(TABLE);
					helper.getLevel().getBlockState(pos).useWithoutItem(helper.getLevel(), player,
							new BlockHitResult(pos.getCenter(), Direction.UP, pos, false));
				}
				helper.assertTrue(player.containerMenu != player.inventoryMenu, block + " should be open");
				give(player, 0, Items.OAK_PLANKS, 8);
				assertRefused(helper, player, STICK, CraftStatus.NO_CRAFTING_TABLE);

				player.closeContainer();
				request(player, STICK);
				assertEverything(helper, player, Map.of(Items.OAK_PLANKS, 6, Items.STICK, 4));
			});
			helper.setBlock(TABLE, Blocks.AIR);
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void refusesSpectatorsAndTheDead(GameTestHelper helper) {
		withPlayer(helper, (player, channel) -> {
			give(player, 0, Items.OAK_PLANKS, 8);
			player.setGameMode(GameType.SPECTATOR);
			assertRefused(helper, player, STICK, CraftStatus.PLAYER_CANNOT_CRAFT);
		});
		withPlayer(helper, (player, channel) -> {
			give(player, 0, Items.OAK_PLANKS, 8);
			player.setHealth(0);
			assertRefused(helper, player, STICK, CraftStatus.PLAYER_CANNOT_CRAFT);
		});
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void refusesUnknownFurnaceAndSpecialRecipes(GameTestHelper helper) {
		withPlayer(helper, (player, channel) -> {
			give(player, 0, Items.RAW_IRON, 8);
			give(player, 1, Items.PAPER, 8);
			give(player, 2, Items.GUNPOWDER, 8);
			assertRefused(helper, player, ResourceLocation.withDefaultNamespace("iron_ingot_from_smelting_raw_iron"), CraftStatus.UNKNOWN_RECIPE);
			assertRefused(helper, player, ResourceLocation.fromNamespaceAndPath("consolecrafting", "no_such_recipe"), CraftStatus.UNKNOWN_RECIPE);
			assertRefused(helper, player, ResourceLocation.withDefaultNamespace("firework_rocket"), CraftStatus.UNSUPPORTED_RECIPE);
		});
		helper.succeed();
	}

	/** The player's own 2x2 grid, its result, the cursor and the offhand belong to the normal inventory screen. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void gridAndCursorAreNeitherUsedNorMoved(GameTestHelper helper) {
		withPlayer(helper, (player, channel) -> {
			InventoryMenu menu = player.inventoryMenu;
			menu.getSlot(1).set(new ItemStack(Items.OAK_PLANKS, 8));
			menu.getSlot(3).set(new ItemStack(Items.OAK_PLANKS, 5));
			menu.setCarried(new ItemStack(Items.OAK_PLANKS, 7));
			player.getInventory().offhand.set(0, new ItemStack(Items.OAK_PLANKS, 6));
			helper.assertTrue(menu.getSlot(0).getItem().is(Items.STICK), "the grid should show a result");
			assertRefused(helper, player, STICK, CraftStatus.MISSING_INGREDIENTS);

			give(player, 0, Items.OAK_PLANKS, 2);
			request(player, STICK);

			assertSlot(helper, player, 0, Items.STICK, 4);
			assertSame(helper, List.of(8, 5, 7, 6), List.of(menu.getSlot(1).getItem().getCount(), menu.getSlot(3).getItem().getCount(),
					menu.getCarried().getCount(), player.getInventory().offhand.get(0).getCount()), "planks elsewhere");
			assertSame(helper, 4, menu.getSlot(0).getItem().getCount(), "the grid's own result");
			assertEverything(helper, player, Map.of(Items.OAK_PLANKS, 26, Items.STICK, 4));

			// Closing the normal inventory gives back what was there.
			player.doCloseContainer();
			assertEverything(helper, player, Map.of(Items.OAK_PLANKS, 26, Items.STICK, 4));
		});
		helper.succeed();
	}

	/** Follows the packets like a client does, and must end up with what the server has. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void clientIsToldOfEveryChange(GameTestHelper helper) {
		withPlayer(helper, (player, channel) -> {
			InventoryMenu menu = player.inventoryMenu;
			menu.getSlot(1).set(new ItemStack(Items.OAK_PLANKS, 8));
			menu.setCarried(new ItemStack(Items.DIRT, 7));
			give(player, 0, Items.HONEY_BOTTLE, 6);
			give(player, 30, Items.GLASS_BOTTLE, 62);
			menu.broadcastChanges();
			channel.releaseOutbound();
			List<ItemStack> seen = new ArrayList<>(menu.slots.stream().map(slot -> slot.getItem().copy()).toList());

			request(player, HONEY_BLOCK);

			int changes = 0;
			for (Object message = channel.readOutbound(); message != null; message = channel.readOutbound()) {
				if (message instanceof ClientboundContainerSetSlotPacket packet) {
					assertSame(helper, menu.containerId, packet.getContainerId(), "changed menu");
					seen.set(packet.getSlot(), packet.getItem());
					changes++;
				}
			}
			assertSame(helper, 4, changes, "changed slots");
			helper.assertTrue(ItemStack.listMatches(menu.slots.stream().map(slot -> slot.getItem()).toList(), seen), "client sees " + seen);
			assertEverything(helper, player, Map.of(Items.OAK_PLANKS, 8, Items.DIRT, 7, Items.HONEY_BOTTLE, 2, Items.HONEY_BLOCK, 1,
					Items.GLASS_BOTTLE, 66));
		});
		helper.succeed();
	}

	/** Possible only without a table: opening one needs the hand that is drinking. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void craftingAwayWhatIsBeingDrunkDoesNotUseItTwice(GameTestHelper helper) {
		for (int bottles : List.of(1, 2)) {
			withPlayer(helper, (player, channel) -> {
				player.getInventory().selected = 0;
				give(player, 0, Items.HONEY_BOTTLE, bottles);
				player.startUsingItem(InteractionHand.MAIN_HAND);
				helper.assertTrue(player.isUsingItem(), "player should be drinking");
				request(player, SUGAR);
				for (int tick = 0; tick < 60; tick++) {
					player.doTick();
				}
				helper.assertTrue(!player.isUsingItem(), "player should be done drinking");
				assertEverything(helper, player, Map.of(Items.SUGAR, 3, Items.GLASS_BOTTLE, bottles));
			});
		}
		helper.succeed();
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void namedDamagedAndFilledItemsAreNeverConsumed(GameTestHelper helper) {
		ItemStack named = new ItemStack(Items.OAK_PLANKS, 8);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Keepsake"));
		ItemStack damaged = new ItemStack(Items.FISHING_ROD);
		damaged.setDamageValue(1);
		ItemStack filled = new ItemStack(Items.CHEST);
		filled.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND, 64))));
		ItemStack modded = new ItemStack(Items.CHEST);
		modded.set(ModdedTestItems.CONTENTS, "64 diamonds");

		assertNeverConsumed(helper, named, new ItemStack(Items.OAK_PLANKS, 2), ItemStack.EMPTY, STICK, Items.STICK, 4);
		assertNeverConsumed(helper, damaged, new ItemStack(Items.FISHING_ROD), new ItemStack(Items.CARROT),
				ResourceLocation.withDefaultNamespace("carrot_on_a_stick"), Items.CARROT_ON_A_STICK, 1);
		for (ItemStack chest : List.of(filled, modded)) {
			assertNeverConsumed(helper, chest, new ItemStack(Items.CHEST), new ItemStack(Items.TRIPWIRE_HOOK),
					ResourceLocation.withDefaultNamespace("trapped_chest"), Items.TRAPPED_CHEST, 1);
		}
		helper.succeed();
	}

	private static void assertNeverConsumed(GameTestHelper helper, ItemStack valuable, ItemStack plain, ItemStack other,
			ResourceLocation recipe, Item result, int resultCount) {
		withPlayer(helper, (player, channel) -> {
			player.getInventory().items.set(0, valuable.copy());
			player.getInventory().items.set(1, other.copy());
			assertRefused(helper, player, recipe, CraftStatus.MISSING_INGREDIENTS);

			player.getInventory().items.set(2, plain.copy());
			request(player, recipe);
			request(player, recipe);
			helper.assertTrue(ItemStack.matches(valuable, player.getInventory().items.get(0)), valuable + " should be untouched");
			assertEverything(helper, player, Map.of(valuable.getItem(), valuable.getCount(), result, resultCount));
		});
	}

	@GameTest(template = EMPTY_STRUCTURE)
	public void limitedCraftingNeedsTheRecipeUnlocked(GameTestHelper helper) {
		withPlayer(helper, (player, channel) -> {
			MinecraftServer server = helper.getLevel().getServer();
			GameRules.BooleanValue rule = helper.getLevel().getGameRules().getRule(GameRules.RULE_LIMITED_CRAFTING);
			boolean original = rule.get();
			rule.set(true, server);
			try {
				give(player, 0, Items.OAK_PLANKS, 8);
				player.resetRecipes(List.of(helper.getLevel().getRecipeManager().byKey(STICK).orElseThrow()));
				assertRefused(helper, player, STICK, CraftStatus.RECIPE_LOCKED);
				player.awardRecipesByKey(List.of(STICK));
				request(player, STICK);
				assertEverything(helper, player, Map.of(Items.OAK_PLANKS, 6, Items.STICK, 4));
			} finally {
				rule.set(original, server);
			}
		});
		helper.succeed();
	}

	/** Uses up CraftLimits.REQUEST_BURST with one kind of request. Only REQUESTS_PER_SECOND may be left for the other. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void bothRequestsShareOneLimit(GameTestHelper helper) {
		withPlayer(helper, (player, channel) -> {
			give(player, 0, Items.OAK_PLANKS, 64);
			long start = System.nanoTime();
			for (int i = 0; i < 200; i++) {
				CraftRequestGameTest.request(player, STICK);
			}
			for (int i = 0; i < 32; i++) {
				request(player, STICK);
			}
			assertFewCrafts(helper, player, start);
		});
		withPlayer(helper, (player, channel) -> {
			helper.setBlock(TABLE, Blocks.CRAFTING_TABLE);
			openTable(helper, player);
			give(player, 0, Items.OAK_PLANKS, 64);
			long start = System.nanoTime();
			for (int i = 0; i < 200; i++) {
				request(player, STICK);
			}
			for (int i = 0; i < 32; i++) {
				CraftRequestGameTest.request(player, STICK);
			}
			assertFewCrafts(helper, player, start);
		});
		helper.succeed();
	}

	private static void assertFewCrafts(GameTestHelper helper, ServerPlayer player, long start) {
		double seconds = (System.nanoTime() - start) / 1e9;
		Map<Item, Integer> after = everything(helper, player);
		int crafts = after.getOrDefault(Items.STICK, 0) / 4;
		helper.assertTrue(crafts < 32 && crafts <= 1 + 40 * seconds, crafts + " crafts in " + seconds + " seconds");
		assertSame(helper, 64, after.get(Items.OAK_PLANKS) + 2 * crafts, "planks left and used");
	}

	/** The older request keeps needing a table, also for what would fit without one. */
	@GameTest(template = EMPTY_STRUCTURE)
	public void tableRequestStillNeedsATable(GameTestHelper helper) {
		withPlayer(helper, (player, channel) -> {
			give(player, 0, Items.HONEY_BOTTLE, 4);
			give(player, 1, Items.OAK_PLANKS, 8);
			Map<Item, Integer> before = Map.of(Items.HONEY_BOTTLE, 4, Items.OAK_PLANKS, 8);
			for (ResourceLocation recipe : List.of(HONEY_BLOCK, STICK)) {
				CraftRequestGameTest.request(player, recipe);
				assertSame(helper, CraftStatus.NO_CRAFTING_TABLE, CraftRequestHandler.handle(player, recipe), "status");
				assertEverything(helper, player, before);
			}
		});
		helper.succeed();
	}

	private static void request(ServerPlayer player, ResourceLocation recipe) {
		player.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(new InventoryCraftRequestPayload(recipe)));
	}

	/** Asks once over the network, and once directly for the reason. */
	private static void assertRefused(GameTestHelper helper, ServerPlayer player, ResourceLocation recipe, CraftStatus reason) {
		List<ItemStack> before = player.getInventory().items.stream().map(ItemStack::copy).toList();
		Map<Item, Integer> total = everything(helper, player);
		request(player, recipe);
		assertSame(helper, reason, CraftRequestHandler.handleFromInventory(player, recipe), "reason for refusing " + recipe);
		helper.assertTrue(ItemStack.listMatches(before, player.getInventory().items), "a refused craft must change nothing: " + recipe);
		assertEverything(helper, player, total);
	}

	private static void assertSlot(GameTestHelper helper, ServerPlayer player, int slot, Item item, int count) {
		helper.assertTrue(ItemStack.matches(new ItemStack(item, count), player.getInventory().items.get(slot)),
				"slot " + slot + ": expected " + count + " " + item + " but was " + player.getInventory().items.get(slot));
	}

	private static void assertEverything(GameTestHelper helper, ServerPlayer player, Map<Item, Integer> expected) {
		assertSame(helper, expected, everything(helper, player), "all items");
	}

	/** Every real item of the player, dropped ones included, which this also removes from the world. */
	static Map<Item, Integer> everything(GameTestHelper helper, ServerPlayer player) {
		List<ItemStack> stacks = new ArrayList<>(takeDrops(helper, player));
		stacks.addAll(player.getInventory().items);
		stacks.addAll(player.getInventory().armor);
		stacks.addAll(player.getInventory().offhand);
		// Not slot 0, which only shows what the grid would make.
		for (int slot = InventoryMenu.CRAFT_SLOT_START; slot < InventoryMenu.CRAFT_SLOT_END; slot++) {
			stacks.add(player.inventoryMenu.getSlot(slot).getItem());
		}
		stacks.add(player.containerMenu.getCarried());
		return count(stacks);
	}
}
