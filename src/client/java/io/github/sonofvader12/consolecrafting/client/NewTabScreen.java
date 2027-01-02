package io.github.sonofvader12.consolecrafting.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.sonofvader12.consolecrafting.tabs.EditResult;
import io.github.sonofvader12.consolecrafting.tabs.TabDefinition;
import io.github.sonofvader12.consolecrafting.tabs.TabDraft;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Asks for the name of a new tab. */
final class NewTabScreen extends OverTableScreen {
	private static final ResourceLocation DEFAULT_ICON = ResourceLocation.withDefaultNamespace("crafting_table");
	private static final int WIDTH = 200;
	private static final int TEXT_WIDTH = 290;
	private static final int HEIGHT = 150;

	private final TabOptionsScreen options;
	/** Kept after a resize, with what is typed. */
	private EditBox name;
	private Component status = Component.translatable("consolecrafting.new_tab.help");
	private int top;

	NewTabScreen(TabOptionsScreen options) {
		super(Component.translatable("consolecrafting.new_tab.title"), options);
		this.options = options;
	}

	@Override
	protected void init() {
		top = (height - HEIGHT) / 2;
		int x = (width - WIDTH) / 2;
		if (name == null) {
			name = new EditBox(font, WIDTH - 2, Button.DEFAULT_HEIGHT - 2, Component.translatable("consolecrafting.options.name"));
			name.setMaxLength(TabDefinition.MAX_NAME_LENGTH);
		}
		name.setPosition(x + 1, top + 31);
		addRenderableWidget(name);
		addRenderableWidget(Button.builder(Component.translatable("consolecrafting.new_tab.create"), button -> create()).bounds(x, top + 56, WIDTH, Button.DEFAULT_HEIGHT).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose()).bounds(x, top + 80, WIDTH, Button.DEFAULT_HEIGHT).build());
	}

	@Override
	protected void setInitialFocus() {
		setInitialFocus(name);
	}

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) && getFocused() == name) {
			if (heldKeys.press(key)) {
				create();
			}
			return true;
		}
		return super.keyPressed(key, scanCode, modifiers);
	}

	private void create() {
		TabEditorScreen editorScreen = options.editorScreen();
		ResourceLocation icon = options.selected() == null ? DEFAULT_ICON : BuiltInRegistries.ITEM.getKey(options.selected().getItem());
		TabDraft.NewTab created = editorScreen.editor().draft().newTab(name.getValue(), icon);
		if (created.result() != EditResult.DONE) {
			status = created.result() == EditResult.NAME_BLANK ? Component.translatable("consolecrafting.new_tab.blank") : TabTexts.problem(created.result());
			minecraft.getNarrator().sayNow(status);
			return;
		}
		editorScreen.editor().update();
		editorScreen.editor().select(created.id(), Optional.empty());
		minecraft.setScreen(editorScreen);
		editorScreen.showNews(Component.translatable("consolecrafting.new_tab.done", TabTexts.shortName(name.getValue().strip())));
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, top, 0xFFFFFFFF);
		graphics.drawString(font, Component.translatable("consolecrafting.options.name"), (width - WIDTH) / 2, top + 18, 0xFFA0A0A0);
		MultiLineTextWidget text = new MultiLineTextWidget(status, font).setMaxWidth(TEXT_WIDTH).setMaxRows(4).setCentered(true);
		text.setPosition((width - text.getWidth()) / 2, top + 110);
		text.render(graphics, mouseX, mouseY, partialTick);
	}
}
