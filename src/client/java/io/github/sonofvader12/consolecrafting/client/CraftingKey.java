package io.github.sonofvader12.consolecrafting.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Opens the console screen without a crafting table, and closes it again. Unbound until the player picks a key. */
public final class CraftingKey {
	/** Made before it is registered, because Controlify may ask for it first. A controller's button presses it too. */
	static final KeyMapping KEY = new KeyMapping("key.consolecrafting.crafting", InputConstants.UNKNOWN.getValue(), "key.categories.consolecrafting");

	private CraftingKey() {
	}

	static void register() {
		KeyBindingHelper.registerKeyBinding(KEY);
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			boolean pressed = false;
			while (KEY.consumeClick()) {
				pressed = true;
			}
			if (pressed && client.screen == null && client.getOverlay() == null && client.player != null) {
				CraftingScreenSwap.openWithoutTable();
			}
		});
	}

	/**
	 * Called by a mixin after Minecraft has counted a key press in the world. A held key keeps reporting presses, and
	 * those would open the screen again right after the key has closed it.
	 */
	public static void afterClick(int key, int scanCode, int action) {
		if (action == GLFW.GLFW_REPEAT && KEY.matches(key, scanCode)) {
			KEY.consumeClick();
		}
	}

	/** Whether the player holds it on the keyboard. A mouse button does not repeat, so that never matters. */
	static boolean isHeld() {
		InputConstants.Key bound = KeyBindingHelper.getBoundKeyOf(KEY);
		return switch (bound.getType()) {
			case KEYSYM -> !bound.equals(InputConstants.UNKNOWN)
					&& InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), bound.getValue());
			// A key without a code of its own, whose state only Minecraft knows.
			case SCANCODE -> KEY.isDown();
			case MOUSE -> false;
		};
	}

	/** The code that screens get for this key. */
	static int code() {
		InputConstants.Key bound = KeyBindingHelper.getBoundKeyOf(KEY);
		return bound.getType() == InputConstants.Type.KEYSYM ? bound.getValue() : InputConstants.UNKNOWN.getValue();
	}
}
