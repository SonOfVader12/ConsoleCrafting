package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.network.CraftRequestPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.CraftingMenu;

/** Opens the console screen in place of the vanilla crafting table screen. */
public final class CraftingScreenSwap {
	private static boolean keepVanilla;

	private CraftingScreenSwap() {
	}

	/** Called by a mixin for every screen about to open. */
	public static Screen replace(Screen opening) {
		// Only the exact vanilla class: another mod's subclass is that mod's own screen.
		if (keepVanilla || opening == null || opening.getClass() != CraftingScreen.class) {
			return opening;
		}
		// Without the mod on the server, or without tabs, only the vanilla screen can craft.
		if (!ClientPlayNetworking.canSend(CraftRequestPayload.TYPE) || ClientTabs.current().tabs().isEmpty()) {
			return opening;
		}
		return new ConsoleCraftingScreen(((CraftingScreen) opening).getMenu(), opening.getTitle());
	}

	/** Shows the vanilla grid for the table that is already open, for recipes the console screen cannot offer. */
	static void openVanilla(CraftingMenu menu, Component title) {
		Minecraft minecraft = Minecraft.getInstance();
		keepVanilla = true;
		try {
			minecraft.setScreen(new CraftingScreen(menu, minecraft.player.getInventory(), title));
		} finally {
			keepVanilla = false;
		}
	}
}
