package io.github.sonofvader12.consolecrafting.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;

/** Opens the settings in the world. Unbound until the player picks a key. */
final class SettingsKey {
	private SettingsKey() {
	}

	static void register() {
		KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.consolecrafting.settings",
				InputConstants.UNKNOWN.getValue(), "key.categories.consolecrafting"));
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (key.consumeClick()) {
				if (client.screen == null && client.player != null) {
					client.setScreen(new SettingsScreen(null));
				}
			}
		});
	}
}
