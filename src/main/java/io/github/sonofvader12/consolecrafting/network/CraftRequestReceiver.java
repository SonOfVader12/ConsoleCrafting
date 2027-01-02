package io.github.sonofvader12.consolecrafting.network;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.github.sonofvader12.consolecrafting.craft.CraftLimits;
import io.github.sonofvader12.consolecrafting.craft.CraftRequestHandler;
import io.github.sonofvader12.consolecrafting.craft.CraftStatus;
import java.util.UUID;
import java.util.function.BiFunction;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Takes craft requests from players, drops floods of them, and tells players about refusals. */
public final class CraftRequestReceiver {
	/** Shared by both kinds of request, so that using both allows no more. Used only on the server thread. */
	private static final CraftLimits LIMITS = new CraftLimits();

	private CraftRequestReceiver() {
	}

	public static void register() {
		PayloadTypeRegistry.playC2S().register(CraftRequestPayload.TYPE, CraftRequestPayload.CODEC);
		PayloadTypeRegistry.playC2S().register(InventoryCraftRequestPayload.TYPE, InventoryCraftRequestPayload.CODEC);
		PayloadTypeRegistry.playS2C().register(CraftRefusedPayload.TYPE, CraftRefusedPayload.CODEC);
		// Fabric already runs play payload handlers on the server thread.
		ServerPlayNetworking.registerGlobalReceiver(CraftRequestPayload.TYPE,
				(payload, context) -> receive(context.player(), payload.recipeId(), CraftRequestHandler::handle));
		ServerPlayNetworking.registerGlobalReceiver(InventoryCraftRequestPayload.TYPE,
				(payload, context) -> receive(context.player(), payload.recipeId(), CraftRequestHandler::handleFromInventory));
		// Can run on a network thread. Going through the queue also puts it behind requests that already arrived.
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			UUID player = handler.player.getUUID();
			server.execute(() -> LIMITS.forget(player));
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> LIMITS.forgetAll());
	}

	private static void receive(ServerPlayer player, ResourceLocation recipeId,
			BiFunction<ServerPlayer, ResourceLocation, CraftStatus> handler) {
		// A kicked player's last requests can arrive after the disconnect, and would be remembered forever.
		if (player.hasDisconnected()) {
			return;
		}
		long now = System.nanoTime();
		CraftStatus status = LIMITS.allowRequest(player.getUUID(), now)
				? handler.apply(player, recipeId)
				: CraftStatus.RATE_LIMITED;
		if (status != CraftStatus.CRAFTED && LIMITS.allowReport(player.getUUID(), now)) {
			ConsoleCrafting.LOGGER.debug("Rejected craft of {} by {}: {}", recipeId, player.getScoreboardName(), status);
			if (ServerPlayNetworking.canSend(player, CraftRefusedPayload.TYPE)) {
				ServerPlayNetworking.send(player, new CraftRefusedPayload(status));
			}
		}
	}
}
