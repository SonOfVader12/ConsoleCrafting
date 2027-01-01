package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.network.CraftRefusedPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.chat.Component;

/** Shows why the server refused a craft. */
final class CraftRefusalReceiver {
	private CraftRefusalReceiver() {
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(CraftRefusedPayload.TYPE, (payload, context) -> {
			Component message = Component.translatable(payload.translationKey());
			if (context.client().screen instanceof ConsoleCraftingScreen screen) {
				screen.showRefusal(payload.reason(), message);
			} else {
				context.player().displayClientMessage(message, true);
			}
		});
	}
}
