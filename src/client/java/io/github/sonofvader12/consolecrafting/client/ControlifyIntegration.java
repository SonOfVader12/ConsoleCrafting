package io.github.sonofvader12.consolecrafting.client;

import dev.isxander.controlify.api.ControlifyApi;
import dev.isxander.controlify.api.entrypoint.ControlifyEntrypoint;
import dev.isxander.controlify.api.entrypoint.InitContext;
import dev.isxander.controlify.api.entrypoint.PreInitContext;
import dev.isxander.controlify.screenop.ScreenProcessorProvider;

/** Controlify is optional: only its own entrypoint may load this class and {@link ConsoleCraftingController}. */
public class ControlifyIntegration implements ControlifyEntrypoint {
	@Override
	public void onControlifyPreInit(PreInitContext context) {
		ScreenProcessorProvider.registerProvider(ConsoleCraftingScreen.class, ConsoleCraftingController::new);
	}

	@Override
	public void onControlifyInit(InitContext context) {
	}

	@Override
	public void onControllersDiscovered(ControlifyApi controlify) {
	}
}
