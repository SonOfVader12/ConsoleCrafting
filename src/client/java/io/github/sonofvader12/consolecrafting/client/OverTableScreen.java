package io.github.sonofvader12.consolecrafting.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.sonofvader12.consolecrafting.tabs.HeldKeys;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** A screen that may lie over the crafting screen, whose crafting table, if it has one, then has to stay open on the server. */
abstract class OverTableScreen extends Screen {
	/** Null when opened in the world. */
	protected final Screen parent;
	protected final HeldKeys heldKeys = new HeldKeys();

	OverTableScreen(Component title, Screen parent) {
		super(title);
		this.parent = parent;
	}

	/** The crafting screen at the bottom of it all, if there is one. */
	final Optional<ConsoleCraftingScreen> craftingScreen() {
		if (parent instanceof ConsoleCraftingScreen crafting) {
			return Optional.of(crafting);
		}
		return parent instanceof OverTableScreen screen ? screen.craftingScreen() : Optional.empty();
	}

	/** Goes back to where the player came from. */
	final void showParent() {
		if (parent instanceof ConsoleCraftingScreen crafting) {
			CraftingScreenSwap.returnTo(crafting);
		} else {
			Minecraft.getInstance().setScreen(parent);
		}
	}

	@Override
	public void onClose() {
		showParent();
	}

	@Override
	public void tick() {
		// The server normally closes this screen itself; this mirrors the safety check of the crafting screens.
		craftingScreen().filter(crafting -> !crafting.isStillOpen()).ifPresent(ConsoleCraftingScreen::close);
	}

	/** Over an open table the game must keep running, or the server could not close it. */
	@Override
	public boolean isPauseScreen() {
		return parent == null || parent.isPauseScreen();
	}

	/** A key held since before this screen came up does nothing here until it is released. */
	@Override
	public void added() {
		heldKeys.clear();
		long window = Minecraft.getInstance().getWindow().getWindow();
		for (int key = GLFW.GLFW_KEY_SPACE; key <= GLFW.GLFW_KEY_LAST; key++) {
			if (InputConstants.isKeyDown(window, key)) {
				heldKeys.press(key);
			}
		}
		heldKeys.spend();
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		return !heldKeys.press(key) || super.keyPressed(key, scanCode, modifiers);
	}

	@Override
	public boolean keyReleased(int key, int scanCode, int modifiers) {
		heldKeys.release(key);
		return super.keyReleased(key, scanCode, modifiers);
	}

	/** The key that opened this screen must not type its letter here. */
	@Override
	public boolean charTyped(char character, int modifiers) {
		return heldKeys.isLatestSpent() || super.charTyped(character, modifiers);
	}

	/** Runs after a resize. Keeps the focus on a widget that was added again. */
	@Override
	protected void rebuildWidgets() {
		GuiEventListener focused = getFocused();
		super.rebuildWidgets();
		if (focused != null && children().contains(focused)) {
			setFocused(focused);
		}
	}
}
