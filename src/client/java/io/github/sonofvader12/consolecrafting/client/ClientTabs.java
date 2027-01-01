package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.github.sonofvader12.consolecrafting.network.TabLayoutPayload;
import io.github.sonofvader12.consolecrafting.tabs.ResolvedTabs;
import io.github.sonofvader12.consolecrafting.tabs.TabFolder;
import io.github.sonofvader12.consolecrafting.tabs.TabLayout;
import io.github.sonofvader12.consolecrafting.tabs.TabResolver;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.item.crafting.RecipeType;

/** The tabs to show on the current server. Use only on the client thread. */
public final class ClientTabs {
	/** Null until the server sends one. */
	private static TabLayout serverLayout;
	private static boolean hasRecipes;
	private static boolean outdated;
	private static ResolvedTabs resolved = ResolvedTabs.EMPTY;

	private ClientTabs() {
	}

	static void register() {
		ClientPlayNetworking.registerGlobalReceiver(TabLayoutPayload.TYPE, (payload, context) -> {
			serverLayout = payload.layout();
			outdated = true;
		});
		// A proxy can move the player to another server without a disconnect, so joining clears too.
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> clear());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(ClientTabs::clear));
		// Recipes and layout usually arrive together; waiting for the end of the tick resolves them once.
		ClientTickEvents.END_CLIENT_TICK.register(client -> current());
	}

	/** Empty until the recipes have arrived. Recalculated when they, or the server's layout, change. */
	public static ResolvedTabs current() {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (outdated && hasRecipes && connection != null) {
			outdated = false;
			// The built-in tabs stand in when the server sends none.
			TabLayout base = serverLayout != null ? serverLayout : TabFolder.builtIn();
			resolved = TabResolver.resolve(base.overriddenBy(TabFolder.configured()),
					connection.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING), connection.registryAccess(), TabResolver::modName);
			ConsoleCrafting.LOGGER.info("Crafting tabs from {}: {}", serverLayout != null ? "the server" : "this mod", resolved.summary());
		}
		return resolved;
	}

	/** Called by a mixin. */
	public static void onRecipesReceived() {
		hasRecipes = true;
		outdated = true;
	}

	private static void clear() {
		serverLayout = null;
		hasRecipes = false;
		outdated = false;
		resolved = ResolvedTabs.EMPTY;
	}
}
