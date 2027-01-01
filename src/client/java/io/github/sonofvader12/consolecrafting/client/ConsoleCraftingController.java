package io.github.sonofvader12.consolecrafting.client;

import dev.isxander.controlify.Controlify;
import dev.isxander.controlify.InputMode;
import dev.isxander.controlify.api.bind.InputBinding;
import dev.isxander.controlify.api.bind.InputBindingSupplier;
import dev.isxander.controlify.api.buttonguide.ButtonGuideApi;
import dev.isxander.controlify.bindings.ControlifyBindings;
import dev.isxander.controlify.controller.ControllerEntity;
import dev.isxander.controlify.screenop.ScreenProcessor;
import dev.isxander.controlify.utils.HoldRepeatHelper;
import dev.isxander.controlify.virtualmouse.VirtualMouseHandler;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Turns controller input into the screen's own actions. Controlify still decides what each button is bound to, how
 * fast a held direction repeats, and when its virtual mouse replaces all of this.
 */
final class ConsoleCraftingController extends ScreenProcessor<ConsoleCraftingScreen> {
	private static final int HINT_COLOR = 0xFFFFFFFF;
	private static final int HINT_SPACING = 12;

	/** About seven crafts a second while held, far below the server's limit. */
	private final HoldRepeatHelper craftRepeat = createHoldRepeatHelper();
	private boolean holdingCraft;
	private boolean justSwitchedInput;

	ConsoleCraftingController(ConsoleCraftingScreen screen) {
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

	/** Moves the selection where other screens would move the focus. */
	@Override
	protected Supplier<Boolean> createScreenNavigationFunc(ScreenDirection direction) {
		return () -> {
			int by = direction.isPositive() ? 1 : -1;
			switch (direction) {
				case LEFT, RIGHT -> screen.moveSlot(by);
				case UP, DOWN -> screen.moveVariant(by);
			}
			return true;
		};
	}

	/** Acts on the press, not on the release like most screens, so that a button held since before does nothing. */
	@Override
	protected void handleButtons(ControllerEntity controller) {
		InputBinding craft = ControlifyBindings.GUI_PRESS.on(controller);
		boolean craftPressed = isPressed(craft);
		holdingCraft = craftPressed || holdingCraft && craft.digitalNow();
		if (craftPressed) {
			craftRepeat.reset();
		}
		if (craftPressed || holdingCraft && craftRepeat.canNavigate()) {
			craftRepeat.onNavigate();
			screen.requestCraftWithSound();
		}

		if (isPressed(ControlifyBindings.GUI_BACK.on(controller))) {
			playClackSound();
			screen.onClose();
		} else if (isPressed(ControlifyBindings.GUI_ABSTRACT_ACTION_1.on(controller))) {
			playClackSound();
			screen.openSettings();
		} else if (isPressed(ControlifyBindings.GUI_ABSTRACT_ACTION_2.on(controller))) {
			playClackSound();
			screen.openRegularGrid();
		}
	}

	/** Otherwise a button focused by a mouse click would take the craft button's presses. */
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
		addHint(screen.craftButton(), ControlifyBindings.GUI_PRESS);
		addHint(screen.settingsButton(), ControlifyBindings.GUI_ABSTRACT_ACTION_1);
		addHint(screen.regularGridButton(), ControlifyBindings.GUI_ABSTRACT_ACTION_2);
	}

	/** With the virtual mouse these buttons click instead. */
	private static void addHint(Button button, InputBindingSupplier binding) {
		ButtonGuideApi.addGuideToButton(button, binding, shown -> !Controlify.instance().virtualMouseHandler().isVirtualMouseEnabled());
	}

	/** The actions without a button of their own. Controlify calls this with mouse and keyboard too. */
	@Override
	protected void render(ControllerEntity controller, GuiGraphics graphics, float partialTick, Optional<VirtualMouseHandler> virtualMouse) {
		if (!Controlify.instance().currentInputMode().isController() || virtualMouse.isPresent()
				|| !controller.settings().generic.guide.showScreenGuides) {
			return;
		}
		drawHint(graphics, 0, "change_tab", ControlifyBindings.GUI_PREV_TAB.on(controller), ControlifyBindings.GUI_NEXT_TAB.on(controller));
		drawHint(graphics, 1, "close", ControlifyBindings.GUI_BACK.on(controller));
	}

	private void drawHint(GuiGraphics graphics, int line, String action, InputBinding... bindings) {
		MutableComponent glyphs = Component.empty();
		for (InputBinding binding : bindings) {
			if (binding.isUnbound()) {
				return;
			}
			glyphs.append(binding.inputGlyph());
		}
		Font font = minecraft.font;
		ScreenRectangle area = screen.hintArea();
		Component hint = glyphs.copy().append(" ").append(Component.translatable("consolecrafting.screen.hint." + action));
		// A long translation must not run into the buttons.
		Component shown = font.width(hint) <= area.width() ? hint : glyphs;
		graphics.drawCenteredString(font, shown, area.left() + area.width() / 2, area.top() + 4 + line * HINT_SPACING, HINT_COLOR);
	}
}
