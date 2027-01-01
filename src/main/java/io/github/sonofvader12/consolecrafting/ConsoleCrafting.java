package io.github.sonofvader12.consolecrafting;

import io.github.sonofvader12.consolecrafting.craft.CraftRequestHandler;
import io.github.sonofvader12.consolecrafting.network.CraftRequestPayload;
import io.github.sonofvader12.consolecrafting.network.ServerTabSync;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ConsoleCrafting implements ModInitializer {
	public static final String MOD_ID = "consolecrafting";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.playC2S().register(CraftRequestPayload.TYPE, CraftRequestPayload.CODEC);
		// Fabric already runs play payload handlers on the server thread.
		ServerPlayNetworking.registerGlobalReceiver(CraftRequestPayload.TYPE,
				(payload, context) -> CraftRequestHandler.handle(context.player(), payload.recipeId()));
		ServerTabSync.register();
		LOGGER.info("Console Crafting loaded");
	}

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
