package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.github.sonofvader12.consolecrafting.settings.Settings;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

public class ConsoleCraftingClient implements ClientModInitializer {
	private static Settings settings;

	static Settings settings() {
		return settings;
	}

	@Override
	public void onInitializeClient() {
		settings = Settings.load(FabricLoader.getInstance().getConfigDir().resolve(ConsoleCrafting.MOD_ID).resolve("settings.json"));
		ClientTabs.register();
		CraftRefusalReceiver.register();
		CraftingKey.register();
		SettingsKey.register();
		ConsoleCrafting.LOGGER.info("Console Crafting client loaded");
	}
}
