package io.github.sonofvader12.consolecrafting.network;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.github.sonofvader12.consolecrafting.tabs.TabDefinition;
import io.github.sonofvader12.consolecrafting.tabs.TabFolder;
import io.github.sonofvader12.consolecrafting.tabs.TabLayout;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

/** Gives players the server's default tabs when they join and after {@code /reload}. */
public final class ServerTabSync {
	/** Always small enough to send. */
	private static TabLayout layout = TabLayout.EMPTY;

	private ServerTabSync() {
	}

	public static void register() {
		PayloadTypeRegistry.playS2C().register(TabLayoutPayload.TYPE, TabLayoutPayload.CODEC);
		ServerLifecycleEvents.SERVER_STARTING.register(server -> layout = layoutToSend(TabFolder.builtIn(), TabFolder.configured()));
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> send(handler.player));
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
			if (success) {
				layout = layoutToSend(TabFolder.builtIn(), TabFolder.configured());
				server.getPlayerList().getPlayers().forEach(ServerTabSync::send);
			}
		});
	}

	static TabLayout layoutToSend(TabLayout builtIn, List<TabDefinition> configured) {
		// In a singleplayer world these are the host's own files, and friends may join it over LAN.
		TabLayout merged = builtIn.overriddenBy(configured).withoutFavorites();
		Optional<String> problem = TabLayoutPayload.sizeProblem(merged);
		if (problem.isPresent()) {
			ConsoleCrafting.LOGGER.error("The server's tab files are too big to send, so players get only the built-in tabs: {}", problem.get());
			return builtIn;
		}
		return merged;
	}

	private static void send(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, TabLayoutPayload.TYPE)) {
			ServerPlayNetworking.send(player, new TabLayoutPayload(layout));
		}
	}
}
