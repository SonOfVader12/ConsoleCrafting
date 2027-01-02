package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.github.sonofvader12.consolecrafting.craft.CraftPlanner;
import io.github.sonofvader12.consolecrafting.network.TabLayoutPayload;
import io.github.sonofvader12.consolecrafting.tabs.FavoriteResult;
import io.github.sonofvader12.consolecrafting.tabs.Favorites;
import io.github.sonofvader12.consolecrafting.tabs.ResetEverythingResult;
import io.github.sonofvader12.consolecrafting.tabs.ResolvedTabs;
import io.github.sonofvader12.consolecrafting.tabs.TabDraft;
import io.github.sonofvader12.consolecrafting.tabs.TabFiles;
import io.github.sonofvader12.consolecrafting.tabs.TabFolder;
import io.github.sonofvader12.consolecrafting.tabs.TabLayout;
import io.github.sonofvader12.consolecrafting.tabs.TabResolver;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

/** The tabs to show on the current server, at a crafting table and without one. Use only on the client thread. */
public final class ClientTabs {
	/** Null until the server sends one. */
	private static TabLayout serverLayout;
	private static boolean hasRecipes;
	/** Null until the editor needs it. */
	private static Set<ResourceLocation> craftableItems;
	private static boolean outdated;
	/** What the tabs below were made from. */
	private static TabLayout resolvedLayout = TabLayout.EMPTY;
	private static ResolvedTabs resolved = ResolvedTabs.EMPTY;
	/** Null until somebody needs it, after every change again. */
	private static ResolvedTabs resolvedWithoutTable;
	/** The items in Favorites, for {@link #isFavorite}. */
	private static Set<ResourceLocation> favorites = Set.of();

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
			TabLayout layout = base().overriddenBy(TabFolder.configured());
			resolvedLayout = layout;
			resolved = resolve(layout);
			resolvedWithoutTable = null;
			favorites = Favorites.items(layout);
			ConsoleCrafting.LOGGER.info("Crafting tabs from {}: {}", usesServerLayout() ? "the server" : "this mod", resolved.summary());
		}
		return resolved;
	}

	/** As {@link #current}, with only the recipes that fit the inventory's grid. Tabs without any are left out. */
	public static ResolvedTabs currentWithoutTable() {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (current().tabs().isEmpty() || connection == null) {
			return ResolvedTabs.EMPTY;
		}
		if (resolvedWithoutTable == null) {
			resolvedWithoutTable = resolve(resolvedLayout, connection, TabResolver.recipesThatFit(
					connection.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING), CraftPlanner.INVENTORY_GRID));
			ConsoleCrafting.LOGGER.info("Crafting tabs without a table: {}", resolvedWithoutTable.summary());
		}
		return resolvedWithoutTable;
	}

	/** Call after the player's tab files have changed. Reads them again, and returns the new {@link #current}. */
	public static ResolvedTabs refresh() {
		outdated = true;
		return current();
	}

	/** The tabs without the player's own files: what resetting a tab brings back. */
	public static TabLayout base() {
		return usesServerLayout() ? serverLayout.withoutFavorites() : TabFolder.builtIn();
	}

	/**
	 * False if the server sends no layout. Also false if this client runs the server itself, open to LAN or not: that
	 * server reads the player's own files, so its layout would bring back the very tabs that the player resets.
	 */
	private static boolean usesServerLayout() {
		return serverLayout != null && !Minecraft.getInstance().hasSingleplayerServer();
	}

	/** An editor for the player's tabs as they are on disk now. Its changes show up after a save and {@link #refresh}. */
	public static TabDraft startDraft() {
		// Asked again each time, because a reload can change the recipes while the editor is open.
		return new TabDraft(base(), TabFolder.read(TabFolder.configFolder()), item -> craftableItems().contains(item));
	}

	/** What a layout looks like with the recipes loaded now, such as that of a draft. Empty when not connected. */
	public static ResolvedTabs resolve(TabLayout layout) {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		return connection == null ? ResolvedTabs.EMPTY
				: resolve(layout, connection, connection.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING));
	}

	private static ResolvedTabs resolve(TabLayout layout, ClientPacketListener connection, List<RecipeHolder<CraftingRecipe>> recipes) {
		return TabResolver.resolve(layout, recipes, connection.registryAccess(), TabResolver::modName);
	}

	/** Cheap enough to ask every frame. */
	public static boolean isFavorite(ResourceLocation item) {
		return favorites.contains(item);
	}

	/**
	 * Adds or removes a favorite and saves it at once. If that fails, the tabs stay as they are: reading the files
	 * again would take away a Favorites tab whose file has just become unreadable.
	 *
	 * @param tabName the translated name, for a new Favorites tab
	 */
	public static FavoriteResult toggleFavorite(ResourceLocation item, String tabName) {
		FavoriteResult result = Favorites.toggle(TabFolder.configFolder(), base(), item, tabName);
		if (result instanceof FavoriteResult.Added || result instanceof FavoriteResult.Removed) {
			refresh();
		} else {
			ConsoleCrafting.LOGGER.warn("Could not change the favorite {}: {}", item, result);
		}
		return result;
	}

	/** Takes all of the player's tab files away at once, Favorites included, into a backup folder. */
	public static ResetEverythingResult resetEverything() {
		ResetEverythingResult result = TabFiles.resetEverything(TabFolder.configFolder());
		refresh();
		return result;
	}

	private static Set<ResourceLocation> craftableItems() {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		if (craftableItems == null && connection != null) {
			craftableItems = TabResolver.craftableItems(
					connection.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING), connection.registryAccess());
		}
		return craftableItems == null ? Set.of() : craftableItems;
	}

	/** Called by a mixin. */
	public static void onRecipesReceived() {
		hasRecipes = true;
		craftableItems = null;
		outdated = true;
	}

	private static void clear() {
		serverLayout = null;
		hasRecipes = false;
		craftableItems = null;
		favorites = Set.of();
		outdated = false;
		resolvedLayout = TabLayout.EMPTY;
		resolved = ResolvedTabs.EMPTY;
		resolvedWithoutTable = null;
	}
}
