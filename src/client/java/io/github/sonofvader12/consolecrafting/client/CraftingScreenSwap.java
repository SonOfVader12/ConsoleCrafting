package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.network.CraftRequestPayload;
import io.github.sonofvader12.consolecrafting.network.InventoryCraftRequestPayload;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.CraftingMenu;

/** Opens the console screen, in place of the vanilla crafting table screen or without a table, and knows whether it is open. */
public final class CraftingScreenSwap {
	private static boolean keepVanilla;
	/**
	 * The console screen that is open, or null. Not the same as the game's current screen: the settings or another
	 * mod's on-screen keyboard can lie on top of it, and may put it back without telling the game's setScreen.
	 *
	 * <p>At a table, its menu also tells whether it is still open. Without one the menu is the player's own inventory,
	 * which always counts as open, so there this field must be cleared whenever the screen closes.
	 */
	private static ConsoleCraftingScreen tracked;

	private CraftingScreenSwap() {
	}

	/** Called by a mixin for every screen about to open. */
	public static Screen replace(Screen opening) {
		if (opening == null) {
			closeMenuWithScreen();
			return null;
		}
		if (opening instanceof ConsoleCraftingScreen crafting && !crafting.isAtTable()) {
			tracked = crafting;
			return opening;
		}
		// A container's screen takes the place of this one, even the inventory's, which has the same menu.
		if (openScreen().isEmpty() || !tracked.isAtTable() && opening instanceof AbstractContainerScreen<?>) {
			tracked = null;
		}
		// Only the exact vanilla class: another mod's subclass is that mod's own screen.
		if (keepVanilla || opening.getClass() != CraftingScreen.class) {
			return opening;
		}
		if (!ConsoleCraftingClient.settings().enabled()) {
			return opening;
		}
		// Without the mod on the server, or without tabs, only the vanilla screen can craft.
		if (!ClientPlayNetworking.canSend(CraftRequestPayload.TYPE) || ClientTabs.current().tabs().isEmpty()) {
			return opening;
		}
		tracked = new ConsoleCraftingScreen(((CraftingScreen) opening).getMenu(), opening.getTitle());
		return tracked;
	}

	/** The console screen that is still open, even while another screen lies on top of it. */
	static Optional<ConsoleCraftingScreen> openScreen() {
		Minecraft minecraft = Minecraft.getInstance();
		LocalPlayer player = minecraft.player;
		if (tracked == null || player == null) {
			return Optional.empty();
		}
		boolean open = tracked.isAtTable() ? player.containerMenu == tracked.getMenu() : minecraft.screen != null && tracked.isStillOpen();
		return open ? Optional.of(tracked) : Optional.empty();
	}

	static boolean isTracked(ConsoleCraftingScreen screen) {
		return tracked == screen;
	}

	/**
	 * Walking into a nether portal closes the open screen, but vanilla tells the server only about its own container
	 * screens. Without this a table would stay open there. A normal close has already been through
	 * {@link #onContainerClosed} by now.
	 */
	private static void closeMenuWithScreen() {
		Minecraft minecraft = Minecraft.getInstance();
		// Closing the menu below comes back here.
		ConsoleCraftingScreen crafting = stopTracking();
		if (crafting != null && minecraft.player != null && minecraft.player.containerMenu == crafting.getMenu()) {
			minecraft.player.closeContainer();
		}
	}

	/** Called by a mixin. The server knows already, so the screen can close without telling it once more. */
	public static void onContainerClosed() {
		stopTracking();
	}

	private static ConsoleCraftingScreen stopTracking() {
		ConsoleCraftingScreen crafting = tracked;
		LocalPlayer player = Minecraft.getInstance().player;
		tracked = null;
		if (crafting != null && player != null) {
			// A table that is broken mid-craft refuses the craft and closes the screen in the same moment.
			crafting.currentMessage().ifPresent(message -> player.displayClientMessage(message, true));
		}
		return crafting;
	}

	/** For the key and the controller's button, in the world only. Opens the inventory if the console screen cannot open. */
	static void openWithoutTable() {
		Minecraft minecraft = Minecraft.getInstance();
		if (canOpenWithoutTable(minecraft.player)) {
			minecraft.setScreen(new ConsoleCraftingScreen(minecraft.player.inventoryMenu, Component.translatable("container.crafting")));
		} else {
			openInventory();
		}
	}

	private static boolean canOpenWithoutTable(LocalPlayer player) {
		return ConsoleCraftingClient.settings().enabled()
				// False for an older version of the mod too.
				&& ClientPlayNetworking.canSend(InventoryCraftRequestPayload.TYPE)
				&& player.isAlive() && !player.isSpectator() && player.containerMenu == player.inventoryMenu
				&& !ClientTabs.currentWithoutTable().tabs().isEmpty();
	}

	/** The same as vanilla's inventory key. On a horse the server opens the horse's inventory. */
	private static void openInventory() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.gameMode.isServerControlledInventory()) {
			minecraft.player.sendOpenInventory();
		} else {
			minecraft.getTutorial().onOpenInventory();
			minecraft.setScreen(new InventoryScreen(minecraft.player));
		}
	}

	/** Back from the settings, where the player may have switched the console screen off. */
	static void returnTo(ConsoleCraftingScreen screen) {
		if (!screen.isStillOpen()) {
			screen.close();
		} else if (ConsoleCraftingClient.settings().enabled()) {
			Minecraft.getInstance().setScreen(screen);
		} else {
			openVanilla(screen);
		}
	}

	/** Shows the vanilla grid for the table that is already open, or the inventory, for recipes the console screen cannot offer. */
	static void openVanilla(ConsoleCraftingScreen screen) {
		Minecraft minecraft = Minecraft.getInstance();
		if (!(screen.getMenu() instanceof CraftingMenu menu)) {
			if (minecraft.gameMode.isServerControlledInventory()) {
				// The server may not open anything, such as for a horse that is not tamed yet.
				screen.close();
			}
			openInventory();
			return;
		}
		tracked = null;
		keepVanilla = true;
		try {
			minecraft.setScreen(new CraftingScreen(menu, minecraft.player.getInventory(), screen.getTitle()));
		} finally {
			keepVanilla = false;
		}
	}
}
