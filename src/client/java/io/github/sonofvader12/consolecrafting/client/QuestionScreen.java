package io.github.sonofvader12.consolecrafting.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.FrameLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** A text with a few answers below each other. Esc and a controller's back button mean the last one. */
final class QuestionScreen extends OverTableScreen {
	private static final int MAX_TEXT_WIDTH = 290;
	private static final int BUTTON_WIDTH = 200;
	private static final int SPACING = 4;
	private static final int TEXT_SPACING = 8;

	record Answer(Component label, Runnable action) {
		Answer(String key, Runnable action) {
			this(Component.translatable(key), action);
		}
	}

	private final Component text;
	private final List<Answer> answers;
	private final int focused;
	private final List<Button> buttons = new ArrayList<>();

	/** @param focused the answer that Enter gives. Not one that loses something */
	QuestionScreen(Screen parent, Component title, Component text, int focused, Answer... answers) {
		super(title, parent);
		this.text = text;
		this.answers = List.of(answers);
		this.focused = focused;
		for (Answer answer : answers) {
			buttons.add(Button.builder(answer.label(), button -> answer.action().run()).width(BUTTON_WIDTH).build());
		}
	}

	/** Only tells something. */
	static QuestionScreen notice(Screen parent, Component title, Component text, Runnable next) {
		return new QuestionScreen(parent, title, text, 0, new Answer(CommonComponents.GUI_OK, next));
	}

	@Override
	protected void init() {
		LinearLayout layout = LinearLayout.vertical().spacing(SPACING);
		layout.defaultCellSetting().alignHorizontallyCenter();
		layout.addChild(new StringWidget(title, font));
		int room = height - 3 * TEXT_SPACING - 2 * SPACING - font.lineHeight - buttons.size() * (Button.DEFAULT_HEIGHT + SPACING);
		layout.addChild(new MultiLineTextWidget(text, font).setMaxWidth(Math.min(MAX_TEXT_WIDTH, width - 20))
				.setMaxRows(Math.max(1, room / font.lineHeight)).setCentered(true), cell -> cell.padding(0, TEXT_SPACING / 2, 0, TEXT_SPACING));
		buttons.forEach(layout::addChild);
		layout.arrangeElements();
		FrameLayout.centerInRectangle(layout, 0, 0, width, height);
		layout.visitWidgets(this::addRenderableWidget);
	}

	@Override
	protected void setInitialFocus() {
		setInitialFocus(buttons.get(focused));
	}

	/** The text matters as much as the title here. */
	@Override
	public Component getNarrationMessage() {
		return CommonComponents.joinForNarration(title, text);
	}

	@Override
	public void onClose() {
		answers.getLast().action().run();
	}
}
