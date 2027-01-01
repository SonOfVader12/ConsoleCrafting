package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import net.fabricmc.api.ClientModInitializer;

public class ConsoleCraftingClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		TemporaryCraftButton.registerIfEnabled();
		ConsoleCrafting.LOGGER.info("Console Crafting client loaded");
	}
}
