package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.craft.CraftStatus;
import io.github.sonofvader12.consolecrafting.network.CraftRefusedPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.chat.Component;

/** Shows why the server refused a craft. */
final class CraftRefusalReceiver {
	private CraftRefusalReceiver() {
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(CraftRefusedPayload.TYPE, (payload, context) -> {
			Component message = Component.translatable(textFor(payload));
			CraftingScreenSwap.openScreen().ifPresentOrElse(screen -> screen.showRefusal(payload.reason(), message),
					() -> context.player().displayClientMessage(message, true));
		});
	}

	/** Without a table, its being gone or too far away cannot be the problem. */
	private static String textFor(CraftRefusedPayload payload) {
		boolean needsTable = payload.reason().filter(reason -> reason == CraftStatus.NO_CRAFTING_TABLE).isPresent()
				&& CraftRequestSender.wasLatestWithoutTable();
		return needsTable ? "consolecrafting.refused.needs_crafting_table" : payload.translationKey();
	}
}
