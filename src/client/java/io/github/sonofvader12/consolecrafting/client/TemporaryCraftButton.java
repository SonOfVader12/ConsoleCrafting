package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * TEMPORARY: lets a person try a craft request. Delete when the real screen exists (milestone 4).
 * Off by default outside a development environment; the JVM argument {@code -Dconsolecrafting.devButton=true}
 * turns it on in a normal instance. It only sends a request, so the server checks are the same either way.
 */
final class TemporaryCraftButton {
	private static final String ENABLE_PROPERTY = "consolecrafting.devButton";
	private static final ResourceLocation RECIPE = ResourceLocation.withDefaultNamespace("stick");

	private TemporaryCraftButton() {
	}

	static void registerIfEnabled() {
		if (!FabricLoader.getInstance().isDevelopmentEnvironment() && !Boolean.getBoolean(ENABLE_PROPERTY)) {
			return;
		}
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof CraftingScreen) {
				Screens.getButtons(screen).add(Button.builder(Component.literal("DEV: craft stick"), button -> {
					if (!CraftRequestSender.requestCraft(RECIPE)) {
						ConsoleCrafting.LOGGER.warn("Server does not accept Console Crafting requests");
					}
				}).bounds(4, 4, 100, 20).build());
			}
		});
	}
}
