package io.github.sonofvader12.consolecrafting;

import io.github.sonofvader12.consolecrafting.network.CraftRequestReceiver;
import io.github.sonofvader12.consolecrafting.network.ServerTabSync;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ConsoleCrafting implements ModInitializer {
	public static final String MOD_ID = "consolecrafting";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		CraftRequestReceiver.register();
		ServerTabSync.register();
		LOGGER.info("Console Crafting loaded");
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
