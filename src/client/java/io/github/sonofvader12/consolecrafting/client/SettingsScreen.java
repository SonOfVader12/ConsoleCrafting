package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.settings.Settings;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Every change is saved as it is made, so there is nothing to confirm or cancel. */
public class SettingsScreen extends Screen {
	private static final int SWITCH_WIDTH = 210;
	// Fits Minecraft's smallest scaled window, 320 wide.
	private static final int TEXT_WIDTH = 280;

	/** Null when opened in the world. */
	private final Screen parent;
	private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);

	SettingsScreen(Screen parent) {
		super(Component.translatable("consolecrafting.settings.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		Settings settings = ConsoleCraftingClient.settings();
		layout.addTitleHeader(title, font);
		LinearLayout content = layout.addToContents(LinearLayout.vertical().spacing(8));
		content.defaultCellSetting().alignHorizontallyCenter();
		content.addChild(CycleButton.onOffBuilder(settings.enabled()).create(0, 0, SWITCH_WIDTH, Button.DEFAULT_HEIGHT,
				Component.translatable("consolecrafting.settings.enabled"), (button, enabled) -> settings.setEnabled(enabled)));
		content.addChild(new MultiLineTextWidget(Component.translatable("consolecrafting.settings.enabled.description"), font)
				.setMaxWidth(TEXT_WIDTH).setCentered(true));
		layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(200).build());
		layout.visitWidgets(this::addRenderableWidget);
		repositionElements();
	}

	@Override
	protected void repositionElements() {
		layout.arrangeElements();
	}

	@Override
	public void tick() {
		// The server normally closes this screen itself; this mirrors the safety check of the crafting screens.
		if (parent instanceof ConsoleCraftingScreen crafting && !crafting.isStillOpen()) {
			onClose();
		}
	}

	/** @return the crafting screen underneath, or null */
	ConsoleCraftingScreen craftingScreen() {
		return parent instanceof ConsoleCraftingScreen crafting ? crafting : null;
	}

	@Override
	public void onClose() {
		if (parent instanceof ConsoleCraftingScreen crafting) {
			CraftingScreenSwap.returnTo(crafting);
		} else {
			minecraft.setScreen(parent);
		}
	}

	/** Over an open table the game must keep running, or the server could not close it. */
	@Override
	public boolean isPauseScreen() {
		return parent == null || parent.isPauseScreen();
	}
}
