package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.network.CraftRequestPayload;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.CraftingMenu;

/** Opens the console screen in place of the vanilla crafting table screen. */
public final class CraftingScreenSwap {
	private static boolean keepVanilla;
	/**
	 * The console screen of the open table, or null. Not the same as the game's current screen: the settings or another
	 * mod's on-screen keyboard can lie on top of it, and may put it back without telling the game's setScreen.
	 */
	private static ConsoleCraftingScreen tracked;

	private CraftingScreenSwap() {
	}

	/** Called by a mixin for every screen about to open. */
	public static Screen replace(Screen opening) {
		if (opening == null) {
			closeTableWithScreen();
			return null;
		}
		if (openScreen().isEmpty()) {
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

	/** The console screen whose table is still open, even while another screen lies on top of it. */
	static Optional<ConsoleCraftingScreen> openScreen() {
		LocalPlayer player = Minecraft.getInstance().player;
		return Optional.ofNullable(tracked).filter(screen -> player != null && player.containerMenu == screen.getMenu());
	}

	/**
	 * Walking into a nether portal closes the open screen, but vanilla tells the server only about its own container
	 * screens. Without this the table would stay open there. A normal close has already left the menu by now.
	 */
	private static void closeTableWithScreen() {
		Minecraft minecraft = Minecraft.getInstance();
		ConsoleCraftingScreen crafting = tracked;
		// Closing the table below comes back here.
		tracked = null;
		if (crafting == null || minecraft.player == null) {
			return;
		}
		// A table that is broken mid-craft refuses the craft and closes the screen in the same moment.
		crafting.currentMessage().ifPresent(message -> minecraft.player.displayClientMessage(message, true));
		if (minecraft.player.containerMenu == crafting.getMenu()) {
			minecraft.player.closeContainer();
		}
	}

	/** Back from the settings, where the player may have switched the console screen off. */
	static void returnTo(ConsoleCraftingScreen screen) {
		if (!screen.isStillOpen()) {
			screen.close();
		} else if (ConsoleCraftingClient.settings().enabled()) {
			Minecraft.getInstance().setScreen(screen);
		} else {
			openVanilla(screen.getMenu(), screen.getTitle());
		}
	}

	/** Shows the vanilla grid for the table that is already open, for recipes the console screen cannot offer. */
	static void openVanilla(CraftingMenu menu, Component title) {
		Minecraft minecraft = Minecraft.getInstance();
		tracked = null;
		keepVanilla = true;
		try {
			minecraft.setScreen(new CraftingScreen(menu, minecraft.player.getInventory(), title));
		} finally {
			keepVanilla = false;
		}
	}
}
