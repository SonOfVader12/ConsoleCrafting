package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.settings.Settings;
import io.github.sonofvader12.consolecrafting.tabs.ResetEverythingResult;
import io.github.sonofvader12.consolecrafting.tabs.TabFolder;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Every change is saved as it is made, so there is nothing to confirm or cancel. Only resetting the tabs asks first. */
public class SettingsScreen extends OverTableScreen {
	private static final int SWITCH_WIDTH = 210;
	private static final int TABS_BUTTON_WIDTH = 136;
	// Fits Minecraft's smallest scaled window, 320 wide.
	private static final int TEXT_WIDTH = 280;

	private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
	private Button editTabs;
	private Button resetTabs;

	SettingsScreen(Screen parent) {
		super(Component.translatable("consolecrafting.settings.title"), parent);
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
		LinearLayout tabs = content.addChild(LinearLayout.horizontal().spacing(8));
		editTabs = tabs.addChild(Button.builder(Component.translatable("consolecrafting.settings.edit_tabs"), button -> TabEditorScreen.open(this))
				.width(TABS_BUTTON_WIDTH).build());
		resetTabs = tabs.addChild(Button.builder(Component.translatable("consolecrafting.settings.reset_tabs"), button -> askToReset())
				.width(TABS_BUTTON_WIDTH).build());
		layout.addToFooter(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(200).build());
		layout.visitWidgets(this::addRenderableWidget);
		repositionElements();
	}

	/** Runs whenever this screen is shown, also after the editor or a reset. */
	@Override
	protected void repositionElements() {
		layout.arrangeElements();
		showWhatIsPossible();
	}

	private void showWhatIsPossible() {
		editTabs.active = !ClientTabs.current().tabs().isEmpty();
		editTabs.setTooltip(Tooltip.create(Component.translatable("consolecrafting.settings.edit_tabs."
				+ (editTabs.active ? "description" : "unavailable"))));
		TabFolder folder = TabFolder.read(TabFolder.configFolder());
		resetTabs.active = !folder.files().isEmpty();
		resetTabs.setTooltip(Tooltip.create(Component.translatable("consolecrafting.settings.reset_tabs."
				+ (resetTabs.active ? "description" : "unavailable"))));
	}

	@Override
	public void tick() {
		super.tick();
		// The tabs can arrive while this screen is open.
		boolean canEdit = !ClientTabs.current().tabs().isEmpty();
		if (canEdit != editTabs.active) {
			showWhatIsPossible();
		}
	}

	private void askToReset() {
		minecraft.setScreen(new QuestionScreen(this, Component.translatable("consolecrafting.reset_all.title"),
				Component.translatable("consolecrafting.reset_all.question"), 1,
				new QuestionScreen.Answer("consolecrafting.settings.reset_tabs", this::resetTabs),
				new QuestionScreen.Answer(CommonComponents.GUI_CANCEL, () -> minecraft.setScreen(this))));
	}

	private void resetTabs() {
		ResetEverythingResult result = ClientTabs.resetEverything();
		MutableComponent text = Component.translatable("consolecrafting.reset_all.moved", result.moved().size());
		result.backup().ifPresent(backup -> text.append("\n").append(
				Component.translatable("consolecrafting.reset_all.backup", "config/consolecrafting/tabs-backup/" + backup.getFileName())));
		result.problem().ifPresent(problem -> text.append("\n\n").append(
				Component.translatable("consolecrafting.reset_all.problem", TabTexts.shorten(problem))));
		if (!result.left().isEmpty()) {
			text.append("\n\n").append(Component.translatable("consolecrafting.reset_all.left", TabTexts.list(result.left())));
		}
		minecraft.setScreen(QuestionScreen.notice(this, Component.translatable(result.problem().isEmpty()
				? "consolecrafting.reset_all.done" : "consolecrafting.reset_all.failed"), text, () -> minecraft.setScreen(this)));
	}
}
