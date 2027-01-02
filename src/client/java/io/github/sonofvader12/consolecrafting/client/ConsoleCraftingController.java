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
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenDirection;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Turns controller input into the screen's own actions. Controlify still decides what each button is bound to, how
 * fast a held direction repeats, and when its virtual mouse replaces all of this.
 */
final class ConsoleCraftingController extends ScreenProcessor<ConsoleCraftingScreen> {
	private static final int HINT_COLOR = 0xFFFFFFFF;
	/** Stands for the craft button among the held keys, where no real key is negative. */
	private static final int CRAFT_BUTTON = -100;

	/** About seven crafts a second while held, far below the server's limit. */
	private final HoldRepeatHelper craftRepeat = createHoldRepeatHelper();
	/** The buttons whose press switched the input to the controller. */
	private final Set<ResourceLocation> switchedInput = new HashSet<>();
	/** Controlify's on-screen keyboard is a screen of its own, which was opened on top of this one. */
	private boolean keyboardOpened;

	ConsoleCraftingController(ConsoleCraftingScreen screen) {
		super(screen);
	}

	@Override
	public void onControllerUpdate(ControllerEntity controller) {
		if (keyboardOpened) {
			// Updates go to the screen on top, so the keyboard has closed.
			keyboardOpened = false;
			screen.stopTyping();
		}
		super.onControllerUpdate(controller);
		switchedInput.clear();
	}

	/** Controlify uses up the tick of a press that switches from mouse or keyboard to controller, so it is caught a tick late. */
	private boolean isPressed(InputBinding binding) {
		return binding.justPressed() || switchedInput.contains(binding.id());
	}

	/**
	 * A button that is only still held when the input switches does not count as pressed: it may be the one that opened
	 * this screen, or have had its effect already.
	 */
	private void rememberPresses(ControllerEntity controller) {
		Stream.of(ControlifyBindings.GUI_PRESS, ControlifyBindings.GUI_BACK, ControlifyBindings.GUI_ABSTRACT_ACTION_1,
				ControlifyBindings.GUI_ABSTRACT_ACTION_2, ControlifyBindings.GUI_ABSTRACT_ACTION_3, ControlifyBindings.GUI_NEXT_TAB,
				ControlifyBindings.GUI_PREV_TAB, ControlifyIntegration.favorite())
				.map(supplier -> supplier.on(controller)).filter(InputBinding::justPressed).map(InputBinding::id).forEach(switchedInput::add);
	}

	/** Moves the selection where other screens would move the focus. */
	@Override
	protected Supplier<Boolean> createScreenNavigationFunc(ScreenDirection direction) {
		return () -> {
			int by = direction.isPositive() ? 1 : -1;
			screen.stopTyping();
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
		if (craftPressed || !craft.digitalNow()) {
			screen.heldKeys().release(CRAFT_BUTTON);
		}
		if (craftPressed) {
			screen.heldKeys().press(CRAFT_BUTTON);
			craftRepeat.reset();
		}
		if (screen.isTyping()) {
			// Controlify shows this button's icon in a text box, meaning that it opens the keyboard.
			if (craftPressed && !openKeyboard(controller)) {
				screen.stopTyping();
			}
		} else if (screen.heldKeys().counts(CRAFT_BUTTON) && (craftPressed || craftRepeat.canNavigate())) {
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
		} else if (isPressed(ControlifyBindings.GUI_ABSTRACT_ACTION_3.on(controller))) {
			playClackSound();
			screen.startTyping();
			openKeyboard(controller);
		}

		if (isPressed(ControlifyIntegration.favorite().on(controller))) {
			screen.toggleFavorite();
		}
	}

	/** @return false if the player has switched the on-screen keyboard off, and types on a real one */
	private boolean openKeyboard(ControllerEntity controller) {
		tryOpenKeyboard(controller, screen.searchBox());
		return keyboardOpened;
	}

	/** Controlify calls this too, when its virtual mouse clicks the search box. */
	@Override
	public boolean tryOpenKeyboard(ControllerEntity controller, GuiEventListener listener) {
		boolean handled = super.tryOpenKeyboard(controller, listener);
		keyboardOpened = minecraft.screen != screen;
		return handled;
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
		// The first key typed on a real keyboard also switches the input, and must still reach the search box.
		if (!screen.isTyping()) {
			screen.setFocused(null);
		}
		switchedInput.clear();
		keyboardOpened = false;
		if (mode.isController()) {
			Controlify.instance().getCurrentController().ifPresent(this::rememberPresses);
		} else {
			screen.reserveFavoriteHint(false);
		}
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
		boolean shown = Controlify.instance().currentInputMode().isController() && virtualMouse.isEmpty()
				&& controller.settings().generic.guide.showScreenGuides;
		InputBinding favorite = ControlifyIntegration.favorite().on(controller);
		screen.reserveFavoriteHint(shown && !favorite.isUnbound());
		if (!shown) {
			return;
		}
		screen.favoriteHintArea().ifPresent(area -> drawHint(graphics, area, favorite, Component.empty()));
		drawHint(graphics, screen.previousTabHintArea(), ControlifyBindings.GUI_PREV_TAB.on(controller), Component.empty());
		drawHint(graphics, screen.nextTabHintArea(), ControlifyBindings.GUI_NEXT_TAB.on(controller), Component.empty());
		drawHint(graphics, screen.searchHintArea(), ControlifyBindings.GUI_ABSTRACT_ACTION_3.on(controller), Component.empty());
		drawHint(graphics, screen.closeHintArea(), ControlifyBindings.GUI_BACK.on(controller),
				Component.literal(" ").append(Component.translatable("consolecrafting.screen.hint.close")));
	}

	private static void drawHint(GuiGraphics graphics, ScreenRectangle area, InputBinding binding, Component label) {
		if (binding.isUnbound()) {
			return;
		}
		Font font = minecraft.font;
		Component glyph = binding.inputGlyph();
		Component hint = Component.empty().append(glyph).append(label);
		// A long translation must not run into the buttons.
		Component shown = font.width(hint) <= area.width() ? hint : glyph;
		graphics.drawCenteredString(font, shown, area.left() + area.width() / 2, area.top() + (area.height() - 8) / 2, HINT_COLOR);
	}
}
