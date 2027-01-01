package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.network.CraftRequestPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.resources.ResourceLocation;

public final class CraftRequestSender {
	private CraftRequestSender() {
	}

	/** @return false if the server does not have the mod, in which case nothing was sent */
	public static boolean requestCraft(ResourceLocation recipeId) {
		if (!ClientPlayNetworking.canSend(CraftRequestPayload.TYPE)) {
			return false;
		}
		ClientPlayNetworking.send(new CraftRequestPayload(recipeId));
		return true;
	}
}
