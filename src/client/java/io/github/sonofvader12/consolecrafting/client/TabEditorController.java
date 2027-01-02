package io.github.sonofvader12.consolecrafting.client;

import dev.isxander.controlify.Controlify;
import dev.isxander.controlify.InputMode;
import dev.isxander.controlify.api.bind.InputBinding;
import dev.isxander.controlify.api.bind.InputBindingSupplier;
import dev.isxander.controlify.api.buttonguide.ButtonGuideApi;
import dev.isxander.controlify.bindings.ControlifyBindings;
import dev.isxander.controlify.controller.ControllerEntity;
import dev.isxander.controlify.screenop.ScreenProcessor;
import dev.isxander.controlify.virtualmouse.VirtualMouseHandler;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/** Turns controller input into the tab editor's own actions, in the same way as {@link ConsoleCraftingController}. */
final class TabEditorController extends ScreenProcessor<TabEditorScreen> {
	private static final int HINT_COLOR = 0xFFFFFFFF;

	private boolean justSwitchedInput;

	TabEditorController(TabEditorScreen screen) {
		super(screen);
	}

	@Override
	public void onControllerUpdate(ControllerEntity controller) {
		super.onControllerUpdate(controller);
		justSwitchedInput = false;
	}

	/** Controlify uses up the tick of a press that switches from mouse or keyboard to controller, so it is caught a tick late. */
	private boolean isPressed(InputBinding binding) {
		return binding.justPressed() || justSwitchedInput && binding.digitalNow();
	}

	/** Moves the selection, or the place of what is carried, where other screens would move the focus. */
	@Override
	protected Supplier<Boolean> createScreenNavigationFunc(ScreenDirection direction) {
		return () -> {
			int by = direction.isPositive() ? 1 : -1;
			screen.stopFollowingMouse();
			switch (direction) {
				case LEFT, RIGHT -> screen.move(by);
				case UP, DOWN -> screen.moveAcross(by);
			}
			return true;
		};
	}

	/** Acts once on each press. So nothing repeats, and a button held since before the screen opened does nothing. */
	@Override
	protected void handleButtons(ControllerEntity controller) {
		if (act(controller, ControlifyBindings.GUI_BACK, screen::onClose)) {
			return;
		}
		if (act(controller, ControlifyBindings.GUI_PRESS, screen::takeOrPutDown)) {
			return;
		}
		if (act(controller, ControlifyBindings.GUI_ABSTRACT_ACTION_1, screen::takeOneOrSwitchCopying)) {
			return;
		}
		if (act(controller, ControlifyBindings.GUI_ABSTRACT_ACTION_2, screen::openOptionsOrRemove)) {
			return;
		}
		act(controller, ControlifyBindings.GUI_ABSTRACT_ACTION_3, screen::save);
	}

	private boolean act(ControllerEntity controller, InputBindingSupplier supplier, Runnable action) {
		InputBinding binding = supplier.on(controller);
		if (!isPressed(binding)) {
			return false;
		}
		// Other screens act on the release, so one that opens now would take this press for its own.
		binding.guiPressed().onNavigate();
		playClackSound();
		screen.stopFollowingMouse();
		action.run();
		return true;
	}

	/** Otherwise a button focused by a mouse click would take these presses. */
	@Override
	protected boolean handleComponentButtonOverride(ControllerEntity controller) {
		return false;
	}

	@Override
	protected void handleTabNavigation(ControllerEntity controller) {
		boolean next = isPressed(ControlifyBindings.GUI_NEXT_TAB.on(controller));
		if (next || isPressed(ControlifyBindings.GUI_PREV_TAB.on(controller))) {
			playClackSound();
			screen.moveTab(next ? 1 : -1);
		}
	}

	@Override
	public void onInputModeChanged(InputMode mode) {
		screen.setFocused(null);
		justSwitchedInput = true;
	}

	// --- Hints ---

	@Override
	public void onWidgetRebuild() {
		super.onWidgetRebuild();
		addHint(screen.takeButton(), ControlifyBindings.GUI_PRESS);
		addHint(screen.oneButton(), ControlifyBindings.GUI_ABSTRACT_ACTION_1);
		addHint(screen.tabButton(), ControlifyBindings.GUI_ABSTRACT_ACTION_2);
		addHint(screen.finishButton(), ControlifyBindings.GUI_BACK);
		addHint(screen.saveButton(), ControlifyBindings.GUI_ABSTRACT_ACTION_3);
	}

	/** With the virtual mouse these buttons click instead. */
	private static void addHint(Button button, InputBindingSupplier binding) {
		ButtonGuideApi.addGuideToButton(button, binding, shown -> !Controlify.instance().virtualMouseHandler().isVirtualMouseEnabled());
	}

	@Override
	protected void render(ControllerEntity controller, GuiGraphics graphics, float partialTick, Optional<VirtualMouseHandler> virtualMouse) {
		if (Controlify.instance().currentInputMode().isController() && virtualMouse.isEmpty()
				&& controller.settings().generic.guide.showScreenGuides) {
			drawHint(graphics, screen.previousTabHintArea(), ControlifyBindings.GUI_PREV_TAB.on(controller));
			drawHint(graphics, screen.nextTabHintArea(), ControlifyBindings.GUI_NEXT_TAB.on(controller));
		}
	}

	private static void drawHint(GuiGraphics graphics, ScreenRectangle area, InputBinding binding) {
		if (!binding.isUnbound()) {
			graphics.drawCenteredString(minecraft.font, binding.inputGlyph(), area.left() + area.width() / 2, area.top() + (area.height() - 8) / 2, HINT_COLOR);
		}
	}
}
