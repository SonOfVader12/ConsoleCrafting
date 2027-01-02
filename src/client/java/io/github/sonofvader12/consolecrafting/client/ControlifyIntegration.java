package io.github.sonofvader12.consolecrafting.client;

import dev.isxander.controlify.api.ControlifyApi;
import dev.isxander.controlify.api.bind.InputBindingSupplier;
import dev.isxander.controlify.api.entrypoint.ControlifyEntrypoint;
import dev.isxander.controlify.api.entrypoint.InitContext;
import dev.isxander.controlify.api.entrypoint.PreInitContext;
import dev.isxander.controlify.bindings.BindContext;
import dev.isxander.controlify.bindings.input.ButtonInput;
import dev.isxander.controlify.bindings.input.EmptyInput;
import dev.isxander.controlify.controller.input.GamepadInputs;
import dev.isxander.controlify.screenop.ScreenProcessorProvider;
import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import net.minecraft.network.chat.Component;

/**
 * Controlify is optional: only its own entrypoint may load this class, {@link ConsoleCraftingController} and
 * {@link TabEditorController}.
 */
public class ControlifyIntegration implements ControlifyEntrypoint {
	private static InputBindingSupplier favorite;

	/** This mod's own button, because all of Controlify's for screens are in use. Players can change it in Controlify. */
	static InputBindingSupplier favorite() {
		return favorite;
	}

	@Override
	public void onControlifyPreInit(PreInitContext context) {
		favorite = context.bindings().registerBinding(binding -> binding
				.id(ConsoleCrafting.MOD_ID, "favorite")
				.name(Component.translatable("consolecrafting.controller.favorite"))
				.description(Component.translatable("consolecrafting.controller.favorite.description"))
				.category(Component.translatable("key.categories.consolecrafting"))
				// Like Controlify's own: off while its virtual mouse is on, which can click the star instead.
				.allowedContexts(BindContext.REGULAR_SCREEN)
				.defaultInput(new ButtonInput(GamepadInputs.RIGHT_STICK_BUTTON)));
		// Presses the key, so that it does exactly the same. Unbound: no button is free in the world.
		context.bindings().registerBinding(binding -> binding
				.id(ConsoleCrafting.MOD_ID, "crafting")
				.name(Component.translatable("key.consolecrafting.crafting"))
				.description(Component.translatable("consolecrafting.controller.crafting.description"))
				.category(Component.translatable("key.categories.consolecrafting"))
				.allowedContexts(BindContext.IN_GAME)
				.defaultInput(EmptyInput.INSTANCE)
				.keyEmulation(CraftingKey.KEY));
		ScreenProcessorProvider.registerProvider(ConsoleCraftingScreen.class, ConsoleCraftingController::new);
		ScreenProcessorProvider.registerProvider(TabEditorScreen.class, TabEditorController::new);
	}

	@Override
	public void onControlifyInit(InitContext context) {
	}

	@Override
	public void onControllersDiscovered(ControlifyApi controlify) {
	}
}
