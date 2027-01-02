package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.network.CraftRequestPayload;
import io.github.sonofvader12.consolecrafting.network.InventoryCraftRequestPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public final class CraftRequestSender {
	private static boolean latestWithoutTable;

	private CraftRequestSender() {
	}

	/** @return false if the server does not have the mod, in which case nothing was sent */
	public static boolean requestCraft(ResourceLocation recipeId) {
		return send(new CraftRequestPayload(recipeId), false);
	}

	/** @return false if the server does not have the mod or has an older version, in which case nothing was sent */
	public static boolean requestCraftWithoutTable(ResourceLocation recipeId) {
		return send(new InventoryCraftRequestPayload(recipeId), true);
	}

	/** What a refusal is most likely about, as it does not say so itself. */
	static boolean wasLatestWithoutTable() {
		return latestWithoutTable;
	}

	private static boolean send(CustomPacketPayload request, boolean withoutTable) {
		if (!ClientPlayNetworking.canSend(request.type())) {
			return false;
		}
		latestWithoutTable = withoutTable;
		ClientPlayNetworking.send(request);
		return true;
	}
}
