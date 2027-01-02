package io.github.sonofvader12.consolecrafting.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.sonofvader12.consolecrafting.ConsoleCrafting;
import io.github.sonofvader12.consolecrafting.tabs.EditResult;
import io.github.sonofvader12.consolecrafting.tabs.Favorites;
import io.github.sonofvader12.consolecrafting.tabs.ResolvedTabs;
import io.github.sonofvader12.consolecrafting.tabs.SaveResult;
import io.github.sonofvader12.consolecrafting.tabs.TabDraft;
import io.github.sonofvader12.consolecrafting.tabs.TabEditor;
import io.github.sonofvader12.consolecrafting.tabs.TabSelection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * Changes the player's tabs. Looks like the crafting screen: pick something up, move, put it down. Four buttons do
 * everything, and what they do depends on whether something is carried. Nothing is written before {@link #save}.
 */
final class TabEditorScreen extends OverTableScreen {
	private static final int TITLE_Y = 77;
	private static final int PLACE_Y = 87;
	private static final int BUTTONS_Y = 98;
	private static final int BUTTON_WIDTH = 140;
	private static final int BUTTON_HEIGHT = 20;
	private static final int BUTTON_GAP = 2;
	private static final int HELP_Y = 146;
	private static final int TEXT_X = 8;
	private static final int TEXT_WIDTH = TabPanel.WIDTH - 2 * TEXT_X;
	private static final int BOTTOM_BUTTON_WIDTH = 110;

	/** How near to the edge of a slot the mouse means the gap beside it. */
	private static final int GAP_REACH = 5;
	private static final int GAP_COLOR = 0xFF2FA02F;
	private static final int GAP_BORDER = 0xFF0C300C;
	private static final int JOIN_COLOR = 0x7030A0FF;
	private static final int COPY_COLOR = 0xFF1F3FA0;
	private static final int COPY_MARK_COLOR = 0xFF80FF80;
	private static final int REFUSED_COLOR = 0xFFA02020;
	private static final int ABOVE_ITEMS = 300;

	private static final int MESSAGE_MILLIS = 6000;
	private static final int MESSAGE_MAX_LINES = 3;
	private static final int PROBLEM_COLOR = 0xFFFF9090;
	private static final int PROBLEM_BACKGROUND = 0xFF200000;
	private static final int NEWS_COLOR = 0xFFFFFFFF;
	private static final int NEWS_BACKGROUND = 0xFF202020;

	private TabEditor editor;
	private ResolvedTabs knownTabs;
	private TabPanel panel;
	private Button takeButton;
	private Button oneButton;
	private Button tabButton;
	private Button finishButton;
	private Button saveButton;
	private Button discardButton;

	/** Whether the carried thing is drawn at the mouse. Any key or controller button ends it. */
	private boolean followsMouse;
	private double mouseX;
	private double mouseY;
	/** Some tabs were written before saving failed, so that the other screens have to read them. */
	private boolean savedSome;

	private Component message = Component.empty();
	private boolean messageIsProblem;
	private long messageUntil;
	/** Only set while the narrator collects what to say. */
	private Component announcement;

	private TabEditorScreen(Screen parent) {
		super(Component.translatable("consolecrafting.editor.title"), parent);
		editor = newEditor();
	}

	private TabEditor newEditor() {
		knownTabs = ClientTabs.current();
		return new TabEditor(ClientTabs.startDraft(), ClientTabs::resolve, TabPanel.VISIBLE_TABS, TabPanel.VISIBLE_SLOTS);
	}

	/** Over the crafting screen, starts on the recipe selected there and goes back there afterwards. There must be tabs. */
	static void open(SettingsScreen settings) {
		Optional<ConsoleCraftingScreen> below = settings.craftingScreen();
		TabEditorScreen screen = new TabEditorScreen(below.<Screen>map(crafting -> crafting).orElse(settings));
		below.ifPresent(crafting -> screen.editor.select(crafting.selectedTab(), crafting.selectedItem()));
		screen.showWithSkippedFiles();
	}

	/** Names the files that are not in use first, because nothing about them can be seen here. */
	private void showWithSkippedFiles() {
		Minecraft game = Minecraft.getInstance();
		if (editor.draft().skippedFiles().isEmpty()) {
			game.setScreen(this);
		} else {
			game.setScreen(QuestionScreen.notice(this, Component.translatable("consolecrafting.editor.skipped.title"),
					TabTexts.skippedFiles(editor.draft().skippedFiles()), () -> game.setScreen(this)));
		}
	}

	@Override
	protected void init() {
		panel = new TabPanel(font, width, height);
		int x = panel.left + TEXT_X;
		int y = panel.top + BUTTONS_Y;
		takeButton = addButton(x, y, BUTTON_WIDTH, this::takeOrPutDown);
		oneButton = addButton(x + BUTTON_WIDTH + 4, y, BUTTON_WIDTH, this::takeOneOrSwitchCopying);
		tabButton = addButton(x, y + BUTTON_HEIGHT + BUTTON_GAP, BUTTON_WIDTH, this::openOptionsOrRemove);
		finishButton = addButton(x + BUTTON_WIDTH + 4, y + BUTTON_HEIGHT + BUTTON_GAP, BUTTON_WIDTH, this::onClose);
		int bottom = panel.top + TabPanel.HEIGHT + 4;
		saveButton = addButton(panel.left, bottom, BOTTOM_BUTTON_WIDTH, this::save);
		discardButton = addButton(panel.left + TabPanel.WIDTH - BOTTOM_BUTTON_WIDTH, bottom, BOTTOM_BUTTON_WIDTH, this::discard);
		label(saveButton, "save", "ctrl_s");
		label(discardButton, "discard", null);
		showState();
	}

	private Button addButton(int x, int y, int width, Runnable action) {
		return addRenderableWidget(Button.builder(Component.empty(), button -> action.run()).bounds(x, y, width, BUTTON_HEIGHT).build());
	}

	/** The arrow keys and Tab select recipes here, so no button may take the focus. */
	@Override
	protected void setInitialFocus() {
	}

	/** Also after the tab options or a question, which may have changed the draft. */
	@Override
	public void added() {
		super.added();
		editor.update();
	}

	TabEditor editor() {
		return editor;
	}

	Button takeButton() {
		return takeButton;
	}

	Button oneButton() {
		return oneButton;
	}

	Button tabButton() {
		return tabButton;
	}

	Button finishButton() {
		return finishButton;
	}

	Button saveButton() {
		return saveButton;
	}

	ScreenRectangle previousTabHintArea() {
		return panel.previousTabHintArea();
	}

	ScreenRectangle nextTabHintArea() {
		return panel.nextTabHintArea();
	}

	// --- Following the world ---

	@Override
	public void tick() {
		super.tick();
		if (minecraft.screen == this) {
			isSameAsBefore();
		}
	}

	/**
	 * Follows a reload, which can come at any time. Every action asks this first.
	 *
	 * @return false if the player would now act on something else than was on the screen
	 */
	private boolean isSameAsBefore() {
		ResolvedTabs tabs = ClientTabs.current();
		if (tabs == knownTabs || tabs.tabs().isEmpty()) {
			return true;
		}
		knownTabs = tabs;
		Optional<TabEditor.Carried> before = editor.carried();
		boolean same = editor.update();
		if (!same) {
			heldKeys.spend();
		}
		if (before.isPresent() && editor.carried().isEmpty()) {
			showMessage(Component.translatable("consolecrafting.editor.gone", nameOf(before.get())), true);
		}
		showState();
		return same;
	}

	/** Updates the buttons. */
	private void showState() {
		if (takeButton == null) {
			return;
		}
		if (editor.carried().isEmpty()) {
			label(takeButton, "take", "enter");
			takeButton.active = editor.selection().variant().isPresent();
			label(oneButton, "take_one", "shift_enter");
			oneButton.active = editor.canTakeOne();
			label(tabButton, "tab_options", "o");
			tabButton.active = true;
			label(finishButton, "finish", "esc");
		} else {
			label(takeButton, editor.isJoining() ? "put_join" : "put_own", "enter");
			takeButton.active = editor.canPutHere();
			boolean onlyCopy = editor.onlyCopy() != TabEditor.OnlyCopy.NO;
			label(oneButton, onlyCopy ? "only_copy" : editor.isCopying() ? "move_instead" : "copy_instead", "x_or_c");
			oneButton.active = !onlyCopy;
			label(tabButton, "remove", "delete");
			tabButton.active = !editor.carried().get().automatic();
			label(finishButton, "put_back", "esc");
		}
		boolean changed = editor.draft().hasChanges();
		saveButton.active = changed;
		discardButton.active = changed;
	}

	/** @param key which keys do the same, for the tooltip */
	private static void label(Button button, String label, String key) {
		button.setMessage(Component.translatable("consolecrafting.editor.button." + label));
		button.setTooltip(key == null ? null : Tooltip.create(Component.translatable("consolecrafting.editor.key." + key)));
	}

	private void showMessage(Component text, boolean isProblem) {
		message = text;
		messageIsProblem = isProblem;
		messageUntil = Util.getMillis() + MESSAGE_MILLIS;
		// Together with whatever else there is to say, which would otherwise interrupt it a moment later.
		announcement = text;
		triggerImmediateNarration(true);
		announcement = null;
	}

	/** For the tab options, whose results this screen tells when they end there. */
	void showNews(Component text) {
		showMessage(text, false);
	}

	private void hideMessage() {
		messageUntil = 0;
	}

	// --- Actions, the same for every input ---

	/** Whatever is held now has another meaning afterwards. */
	private void stateChanged() {
		heldKeys.spend();
		showState();
	}

	private static void playClick() {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}

	void takeOrPutDown() {
		if (!isSameAsBefore()) {
			return;
		}
		if (editor.carried().isPresent()) {
			putDown();
		} else if (editor.take()) {
			taken();
		} else {
			showMessage(Component.translatable("consolecrafting.editor.nothing_to_take"), true);
		}
	}

	private void taken() {
		hideMessage();
		stateChanged();
		triggerImmediateNarration(true);
	}

	private void putDown() {
		TabEditor.Carried thing = editor.carried().orElseThrow();
		boolean copied = editor.isCopying();
		boolean joined = editor.isJoining();
		EditResult result = editor.putDown();
		stateChanged();
		if (result == EditResult.DONE) {
			showMessage(Component.translatable("consolecrafting.editor." + (copied ? "copied" : "moved") + (joined ? ".joined" : ""),
					nameOf(thing), TabTexts.shortName(editor.selection().tab().name())), false);
		} else {
			showMessage(TabTexts.problem(result), result != EditResult.UNCHANGED);
		}
	}

	void takeOneOrSwitchCopying() {
		if (!isSameAsBefore()) {
			return;
		}
		if (editor.carried().isEmpty()) {
			if (editor.takeOne()) {
				taken();
			} else {
				showMessage(Component.translatable("consolecrafting.editor.only_one"), true);
			}
			return;
		}
		if (editor.switchCopying()) {
			hideMessage();
			stateChanged();
			triggerImmediateNarration(true);
		} else {
			showMessage(whyOnlyCopy(), true);
		}
	}

	private Component whyOnlyCopy() {
		return Component.translatable("consolecrafting.editor.only_copy." + editor.onlyCopy().name().toLowerCase(Locale.ROOT));
	}

	void openOptionsOrRemove() {
		if (!isSameAsBefore()) {
			return;
		}
		if (editor.carried().isEmpty()) {
			hideMessage();
			minecraft.setScreen(new TabOptionsScreen(this));
		} else {
			remove();
		}
	}

	private void remove() {
		TabEditor.Carried thing = editor.carried().orElseThrow();
		String tab = TabTexts.shortName(editor.draft().tab(thing.tab()).map(definition -> definition.name()).orElse(""));
		TabEditor.Removal removal = editor.remove();
		if (removal.result() != EditResult.DONE) {
			showMessage(thing.automatic() ? Component.translatable("consolecrafting.editor.cannot_remove") : TabTexts.problem(removal.result()), true);
			return;
		}
		followsMouse = false;
		stateChanged();
		showMessage(removal.automaticTab()
				.map(automatic -> Component.translatable("consolecrafting.editor.removed.automatic" + (thing.variants().size() == 1 ? "" : ".several"), nameOf(thing), tab, TabTexts.shortName(automatic)))
				.orElseGet(() -> Component.translatable("consolecrafting.editor.removed", nameOf(thing), tab)), false);
	}

	/** Left and right. */
	void move(int by) {
		if (!isSameAsBefore()) {
			return;
		}
		if (editor.carried().isEmpty()) {
			editor.selection().moveSlot(by);
		} else if (editor.canPutHere()) {
			editor.movePlace(by);
		} else {
			showMessage(TabTexts.problem(EditResult.AUTOMATIC_TAB), true);
			return;
		}
		moved();
	}

	/** Up and down. */
	void moveAcross(int by) {
		if (!isSameAsBefore()) {
			return;
		}
		if (editor.carried().isEmpty()) {
			editor.selection().moveVariant(by);
		} else if (!editor.canPutHere()) {
			showMessage(TabTexts.problem(EditResult.AUTOMATIC_TAB), true);
			return;
		} else if (!editor.switchJoining()) {
			showMessage(Component.translatable("consolecrafting.editor.nothing_to_join"), true);
			return;
		}
		moved();
	}

	void moveTab(int by) {
		if (isSameAsBefore()) {
			editor.moveTab(by);
			moved();
		}
	}

	private void moved() {
		showState();
		triggerImmediateNarration(true);
	}

	/** Esc and a controller's back button. Puts back what is carried, or else leaves. */
	@Override
	public void onClose() {
		if (editor.carried().isPresent()) {
			editor.putBack();
			followsMouse = false;
			hideMessage();
			stateChanged();
			triggerImmediateNarration(true);
		} else if (!editor.draft().hasChanges()) {
			leave();
		} else {
			minecraft.setScreen(new QuestionScreen(this, Component.translatable("consolecrafting.editor.leave.title"),
					Component.translatable("consolecrafting.editor.leave.question", TabTexts.tabNames(editor.draft(), editor.draft().changedTabs())), 0,
					new QuestionScreen.Answer("consolecrafting.editor.button.save", this::save),
					new QuestionScreen.Answer("consolecrafting.editor.button.discard", this::leave),
					new QuestionScreen.Answer("consolecrafting.editor.button.keep_editing", this::returnHere)));
		}
	}

	private void returnHere() {
		minecraft.setScreen(this);
	}

	private void leave() {
		if (savedSome) {
			ClientTabs.refresh();
		}
		showParent();
	}

	// --- Saving ---

	void discard() {
		editor.putBack();
		if (!editor.draft().hasChanges()) {
			showState();
			return;
		}
		minecraft.setScreen(new QuestionScreen(this, Component.translatable("consolecrafting.editor.discard.title"),
				Component.translatable("consolecrafting.editor.leave.question", TabTexts.tabNames(editor.draft(), editor.draft().changedTabs())), 1,
				new QuestionScreen.Answer("consolecrafting.editor.button.discard", this::leave),
				new QuestionScreen.Answer("consolecrafting.editor.button.keep_editing", this::returnHere)));
	}

	void save() {
		editor.putBack();
		TabDraft draft = editor.draft();
		if (!draft.hasChanges()) {
			showState();
			showMessage(Component.translatable("consolecrafting.editor.nothing_to_save"), false);
			return;
		}
		SaveResult result = draft.save();
		ConsoleCrafting.LOGGER.info("Saving the tabs: {}", result);
		switch (result) {
			case SaveResult.Saved saved -> {
				ClientTabs.refresh();
				if (saved.takenOver().isEmpty()) {
					showParent();
				} else {
					minecraft.setScreen(QuestionScreen.notice(this, Component.translatable("consolecrafting.editor.saved"),
							Component.translatable("consolecrafting.editor.saved.taken_over", TabTexts.list(saved.takenOver())), this::showParent));
				}
			}
			case SaveResult.Failed failed -> {
				savedSome |= !failed.saved().isEmpty();
				MutableComponent text = Component.translatable("consolecrafting.editor.failed.reason", failed.fileName(), TabTexts.shorten(failed.problem()));
				if (!failed.saved().isEmpty()) {
					text.append("\n\n").append(Component.translatable("consolecrafting.editor.failed.saved", TabTexts.tabNames(draft, failed.saved())));
				}
				text.append("\n\n").append(Component.translatable("consolecrafting.editor.failed.not_saved", TabTexts.tabNames(draft, draft.changedTabs())));
				minecraft.setScreen(new QuestionScreen(this, Component.translatable("consolecrafting.editor.failed"), text, 0,
						new QuestionScreen.Answer("consolecrafting.editor.button.keep_editing", this::returnHere)));
			}
			case SaveResult.Conflict conflict -> minecraft.setScreen(new QuestionScreen(this, Component.translatable("consolecrafting.editor.conflict"),
					Component.translatable("consolecrafting.editor.conflict." + conflict.cause().name().toLowerCase(Locale.ROOT), conflict.fileName())
							.append("\n\n").append(Component.translatable("consolecrafting.editor.conflict.choice")), 1,
					new QuestionScreen.Answer("consolecrafting.editor.button.start_again", this::startAgain),
					new QuestionScreen.Answer("consolecrafting.editor.button.keep_editing", this::returnHere)));
		}
	}

	/** Drops every change and reads the files again. */
	private void startAgain() {
		String tab = editor.selection().tab().id();
		Optional<ResourceLocation> item = editor.selection().variant().map(ResolvedTabs.Variant::itemId);
		ClientTabs.refresh();
		savedSome = false;
		editor = newEditor();
		editor.select(tab, item);
		showWithSkippedFiles();
	}

	// --- Input ---

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if (!heldKeys.press(key)) {
			return true;
		}
		followsMouse = false;
		if (key == InputConstants.KEY_TAB) {
			moveTab(hasShiftDown() ? -1 : 1);
		} else if (key == InputConstants.KEY_PAGEUP) {
			moveTab(-1);
		} else if (key == InputConstants.KEY_PAGEDOWN) {
			moveTab(1);
		} else if (key == InputConstants.KEY_LEFT || minecraft.options.keyLeft.matches(key, scanCode)) {
			move(-1);
		} else if (key == InputConstants.KEY_RIGHT || minecraft.options.keyRight.matches(key, scanCode)) {
			move(1);
		} else if (key == InputConstants.KEY_UP || !hasControlDown() && minecraft.options.keyUp.matches(key, scanCode)) {
			moveAcross(-1);
		} else if (key == InputConstants.KEY_DOWN || !hasControlDown() && minecraft.options.keyDown.matches(key, scanCode)) {
			moveAcross(1);
		} else if (!pressActionKey(key)) {
			return super.keyPressed(key, scanCode, modifiers);
		} else {
			// Only the keys above repeat. Otherwise a held Enter would take and put down in turns.
			heldKeys.spend(key);
		}
		return true;
	}

	private boolean pressActionKey(int key) {
		switch (key) {
			case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_SPACE -> {
				playClick();
				if (hasShiftDown() && editor.carried().isEmpty()) {
					takeOneOrSwitchCopying();
				} else {
					takeOrPutDown();
				}
			}
			case InputConstants.KEY_X -> {
				playClick();
				takeOneOrSwitchCopying();
			}
			case InputConstants.KEY_C -> {
				if (editor.carried().isPresent()) {
					playClick();
					takeOneOrSwitchCopying();
				}
			}
			case InputConstants.KEY_DELETE -> {
				if (editor.carried().isPresent()) {
					playClick();
					openOptionsOrRemove();
				} else {
					showMessage(Component.translatable("consolecrafting.editor.take_first"), true);
				}
			}
			case InputConstants.KEY_O -> {
				if (editor.carried().isEmpty()) {
					playClick();
					openOptionsOrRemove();
				} else {
					showMessage(Component.translatable("consolecrafting.editor.put_down_first"), true);
				}
			}
			case InputConstants.KEY_S -> {
				if (!hasControlDown()) {
					return false;
				}
				playClick();
				save();
			}
			case InputConstants.KEY_ESCAPE -> onClose();
			default -> {
				return false;
			}
		}
		return true;
	}

	/** For the controller. */
	void stopFollowingMouse() {
		followsMouse = false;
	}

	@Override
	public void mouseMoved(double x, double y) {
		boolean moved = x != mouseX || y != mouseY;
		mouseX = x;
		mouseY = y;
		if (moved && editor.carried().isPresent()) {
			followsMouse = true;
			choosePlaceAtMouse();
		}
	}

	/** @return false if the mouse is not over the row */
	private boolean choosePlaceAtMouse() {
		if (!editor.canPutHere() || !isOverRow(mouseX, mouseY)) {
			return false;
		}
		int offset = Math.clamp((int) Math.floor(mouseX) - panel.slotX(0), 0, TabPanel.VISIBLE_SLOTS * TabPanel.SLOT_SIZE);
		int slot = editor.firstSlot() + offset / TabPanel.SLOT_SIZE;
		int within = offset % TabPanel.SLOT_SIZE;
		if (within >= TabPanel.SLOT_SIZE - GAP_REACH) {
			editor.setPlace(false, slot + 1);
		} else {
			editor.setPlace(within >= GAP_REACH, slot);
		}
		showState();
		return true;
	}

	/** Including the lines above and below, and the room on both sides. */
	private boolean isOverRow(double x, double y) {
		return x >= panel.left && x < panel.left + TabPanel.WIDTH && Math.abs(panel.lineAt(y)) <= 1;
	}

	@Override
	public boolean mouseClicked(double x, double y, int button) {
		mouseX = x;
		mouseY = y;
		if (super.mouseClicked(x, y, button)) {
			// Otherwise the clicked button would look selected.
			if (minecraft.screen == this) {
				setFocused(null);
			}
			return true;
		}
		boolean carrying = editor.carried().isPresent();
		if (button == InputConstants.MOUSE_BUTTON_RIGHT && carrying) {
			onClose();
			return true;
		}
		if (button != InputConstants.MOUSE_BUTTON_LEFT || !isSameAsBefore()) {
			return false;
		}
		int tab = panel.tabAt(editor.selection(), x, y);
		if (tab >= 0) {
			editor.selectTab(tab);
			followsMouse = carrying;
			moved();
			return true;
		}
		if (carrying) {
			if (!isOverRow(x, y)) {
				return false;
			}
			choosePlaceAtMouse();
			playClick();
			takeOrPutDown();
			return true;
		}
		return clickedRow(x, y);
	}

	private boolean clickedRow(double x, double y) {
		int slot = panel.slotAt(editor.selection(), x, y);
		if (slot < 0) {
			return false;
		}
		int line = panel.lineAt(y);
		if (slot != editor.selection().slotIndex()) {
			if (line == 0) {
				editor.selection().selectSlot(slot);
				moved();
			}
		} else if (line == 0) {
			playClick();
			takeOrPutDown();
			followsMouse = true;
		} else {
			moveAcross(line);
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (scrollY == 0) {
			return false;
		}
		int step = scrollY > 0 ? -1 : 1;
		TabSelection selection = editor.selection();
		if (y < panel.top) {
			moveTab(step);
		} else if (editor.carried().isPresent() && isOverRow(x, y)) {
			mouseX = x;
			mouseY = y;
			editor.scroll(step);
			choosePlaceAtMouse();
		} else if (editor.carried().isEmpty() && panel.slotAt(selection, x, y) == selection.slotIndex() && selection.variantCount() > 1) {
			moveAcross(step);
		} else {
			move(step);
		}
		return true;
	}

	// --- Texts ---

	private static Component nameOf(TabEditor.Carried thing) {
		Component first = thing.variants().getFirst().result().getHoverName();
		return thing.variants().size() == 1 ? first
				: Component.translatable("consolecrafting.editor.and_more", first, thing.variants().size() - 1);
	}

	private Component tabName(ResolvedTabs.Tab tab) {
		TabEditor.TabState state = editor.state(tab);
		return state == TabEditor.TabState.REGULAR ? Component.literal(tab.name())
				: Component.translatable("consolecrafting.editor.tab." + state.name().toLowerCase(Locale.ROOT), tab.name());
	}

	/** What the tab is, for those that are not ordinary ones. */
	private Optional<Component> aboutTab(ResolvedTabs.Tab tab) {
		TabEditor.TabState state = editor.state(tab);
		if (state != TabEditor.TabState.REGULAR) {
			return Optional.of(Component.translatable("consolecrafting.editor.about." + state.name().toLowerCase(Locale.ROOT)));
		}
		return tab.id().equals(Favorites.TAB_ID) ? Optional.of(Component.translatable("consolecrafting.editor.about.favorites")) : Optional.empty();
	}

	/** What is selected or carried. */
	private Component subject() {
		if (editor.carried().isPresent()) {
			return Component.translatable("consolecrafting.editor." + (editor.isCopying() ? "copying" : "moving"), nameOf(editor.carried().get()));
		}
		TabSelection selection = editor.selection();
		return selection.variant().map(variant -> variant.result().getHoverName())
				.orElse(Component.translatable("consolecrafting.screen.nothing_selected"));
	}

	/** What will happen with it. Empty if nothing is carried and there is nothing to say about the tab. */
	private Component place() {
		TabSelection selection = editor.selection();
		if (editor.carried().isEmpty()) {
			return aboutTab(selection.tab()).orElse(Component.empty());
		}
		if (!editor.canPutHere()) {
			return Component.translatable("consolecrafting.editor.place.automatic");
		}
		if (editor.isOldPlace()) {
			return Component.translatable("consolecrafting.editor.place.old");
		}
		if (editor.place() >= selection.slots().size()) {
			return Component.translatable("consolecrafting.editor.place.last");
		}
		return Component.translatable("consolecrafting.editor.place." + (editor.isJoining() ? "join" : "before"),
				selection.slots().get(editor.place()).variants().getFirst().result().getHoverName());
	}

	@Override
	protected void updateNarrationState(NarrationElementOutput output) {
		MutableComponent shown = Component.empty().append(tabName(editor.selection().tab())).append(", ").append(subject());
		if (!place().getString().isEmpty()) {
			shown.append(", ").append(place());
		}
		if (announcement != null) {
			output.add(NarratedElementType.POSITION, announcement);
		}
		output.add(NarratedElementType.HINT, shown);
	}

	// --- Drawing ---

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		renderTransparentBackground(graphics);
		panel.draw(graphics, editor.selection());
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		TabSelection selection = editor.selection();
		drawTabStates(graphics, selection);
		drawHeader(graphics, selection);
		if (editor.carried().isPresent()) {
			drawRowWhileCarrying(graphics, selection, editor.carried().get(), mouseX, mouseY);
		} else {
			drawRow(graphics, selection);
		}
		drawTexts(graphics);

		int tab = panel.tabAt(selection, mouseX, mouseY);
		if (tab >= 0) {
			List<Component> lines = new ArrayList<>(List.of(tabName(selection.tabs().get(tab))));
			aboutTab(selection.tabs().get(tab)).ifPresent(about -> lines.add(about.copy().withStyle(ChatFormatting.GRAY)));
			graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
		} else if (editor.carried().isEmpty()) {
			hoveredStack(selection, mouseX, mouseY).ifPresent(stack -> graphics.renderTooltip(font, stack, mouseX, mouseY));
		}
	}

	/** Tabs that the crafting screen leaves out look faded. */
	private void drawTabStates(GuiGraphics graphics, TabSelection selection) {
		for (int tab = selection.firstTab(); tab < TabPanel.lastVisibleTab(selection); tab++) {
			ResolvedTabs.Tab shown = selection.tabs().get(tab);
			int x = panel.tabIconX(selection, tab);
			int y = panel.tabIconY();
			if (shown.icon().isEmpty()) {
				graphics.drawCenteredString(font, "?", x + 8, y + 4, 0xFFFFFFFF);
			}
			if (shown.slots().isEmpty()) {
				graphics.fill(RenderType.guiGhostRecipeOverlay(), x, y, x + 16, y + 16, TabPanel.GREYED_OUT);
			}
		}
	}

	private void drawHeader(GuiGraphics graphics, TabSelection selection) {
		int nameWidth = TEXT_WIDTH;
		if (editor.carried().isEmpty() && selection.variantCount() > 1) {
			String position = (selection.variantIndex() + 1) + "/" + selection.variantCount();
			nameWidth -= font.width(position) + 6;
			graphics.drawString(font, position, panel.left + TabPanel.WIDTH - TEXT_X - font.width(position), panel.top + 7, TabPanel.TEXT_COLOR, false);
		}
		drawText(graphics, tabName(selection.tab()), 7, nameWidth, TabPanel.TEXT_COLOR);
		panel.drawTabArrows(graphics, selection);
	}

	private void drawText(GuiGraphics graphics, Component text, int y, int maxWidth, int color) {
		graphics.drawString(font, panel.shorten(text.getString(), maxWidth), panel.left + TEXT_X, panel.top + y, color, false);
	}

	private void drawRow(GuiGraphics graphics, TabSelection selection) {
		int y = panel.top + TabPanel.ROW_Y;
		if (selection.slots().isEmpty()) {
			graphics.blitSprite(TabPanel.SLOT, panel.slotX(0), y, TabPanel.SLOT_SIZE, TabPanel.SLOT_SIZE);
			return;
		}
		drawSlots(graphics, selection, selection.firstSlot());
		int x = panel.slotX(selection.slotIndex() - selection.firstSlot());
		if (selection.variantCount() > 1) {
			drawSlot(graphics, selection.neighbour(-1).result(), x, y - TabPanel.SLOT_SIZE);
			drawSlot(graphics, selection.neighbour(1).result(), x, y + TabPanel.SLOT_SIZE);
		}
		panel.drawSelection(graphics, x);
	}

	private void drawSlots(GuiGraphics graphics, TabSelection selection, int firstSlot) {
		int last = Math.min(firstSlot + TabPanel.VISIBLE_SLOTS, selection.slots().size());
		for (int slot = firstSlot; slot < last; slot++) {
			drawSlot(graphics, selection.variantOf(slot).result(), panel.slotX(slot - firstSlot), panel.top + TabPanel.ROW_Y);
		}
		panel.drawRowArrows(graphics, firstSlot, selection.slots().size());
	}

	private static void drawSlot(GuiGraphics graphics, ItemStack stack, int x, int y) {
		graphics.blitSprite(TabPanel.SLOT, x, y, TabPanel.SLOT_SIZE, TabPanel.SLOT_SIZE);
		graphics.renderItem(stack, x + 1, y + 1);
	}

	/**
	 * A green bar between two slots with the thing above it means a slot of its own. A blue slot with the thing below
	 * it, where variants are, means joining that slot.
	 */
	private void drawRowWhileCarrying(GuiGraphics graphics, TabSelection selection, TabEditor.Carried thing, int mouseX, int mouseY) {
		int y = panel.top + TabPanel.ROW_Y;
		int firstSlot = editor.firstSlot();
		drawSlots(graphics, selection, firstSlot);
		if (selection.slots().isEmpty()) {
			graphics.blitSprite(TabPanel.SLOT, panel.slotX(0), y, TabPanel.SLOT_SIZE, TabPanel.SLOT_SIZE);
		}
		int oldColumn = thing.slot() - firstSlot;
		if (thing.wholeSlot() && !editor.isCopying() && selection.tab().id().equals(thing.tab()) && oldColumn >= 0 && oldColumn < TabPanel.VISIBLE_SLOTS) {
			int x = panel.slotX(oldColumn);
			graphics.fill(RenderType.guiGhostRecipeOverlay(), x + 1, y + 1, x + 17, y + 17, TabPanel.GREYED_OUT);
		}

		ItemStack stack = thing.variants().getFirst().result();
		int column = editor.place() - firstSlot;
		boolean inView = editor.canPutHere() && column >= 0 && column <= TabPanel.VISIBLE_SLOTS - (editor.isJoining() ? 1 : 0);
		int x = panel.slotX(column);
		graphics.pose().pushPose();
		graphics.pose().translate(0, 0, ABOVE_ITEMS);
		if (inView && editor.isJoining()) {
			graphics.fill(x + 1, y + 1, x + 17, y + 17, JOIN_COLOR);
		} else if (inView) {
			graphics.fill(x - 3, y - 2, x + 3, y + TabPanel.SLOT_SIZE + 4, GAP_BORDER);
			graphics.fill(x - 2, y - 1, x + 2, y + TabPanel.SLOT_SIZE + 3, GAP_COLOR);
		}
		graphics.pose().popPose();
		if (inView && editor.isJoining()) {
			panel.drawSelection(graphics, x);
		}
		if (followsMouse || !editor.canPutHere()) {
			graphics.pose().pushPose();
			graphics.pose().translate(0, 0, ABOVE_ITEMS);
			// Beside the pointer, so that the place stays visible under it. Without a place, where a first slot would be.
			drawCarried(graphics, stack, followsMouse ? mouseX + 7 : panel.slotX(0) + 1, followsMouse ? mouseY + 3 : y - TabPanel.SLOT_SIZE - 2);
			graphics.pose().popPose();
		} else if (inView) {
			int itemX = editor.isJoining() ? x : x - TabPanel.SLOT_SIZE / 2;
			int itemY = editor.isJoining() ? y + TabPanel.SLOT_SIZE + 2 : y - TabPanel.SLOT_SIZE - 2;
			graphics.blitSprite(TabPanel.SLOT, itemX, itemY, TabPanel.SLOT_SIZE, TabPanel.SLOT_SIZE);
			drawCarried(graphics, stack, itemX + 1, itemY + 1);
		}
	}

	private void drawCarried(GuiGraphics graphics, ItemStack stack, int x, int y) {
		graphics.renderItem(stack, x, y);
		if (editor.isCopying()) {
			graphics.pose().pushPose();
			graphics.pose().translate(0, 0, 200);
			graphics.drawString(font, "+", x + 11, y + 9, COPY_MARK_COLOR);
			graphics.pose().popPose();
		}
	}

	private void drawTexts(GuiGraphics graphics) {
		boolean carrying = editor.carried().isPresent();
		drawText(graphics, subject(), TITLE_Y, TEXT_WIDTH, carrying && editor.isCopying() ? COPY_COLOR : TabPanel.TEXT_COLOR);
		drawText(graphics, place(), PLACE_Y, TEXT_WIDTH, carrying && !editor.canPutHere() ? REFUSED_COLOR : TabPanel.TEXT_COLOR);

		boolean hasMessage = Util.getMillis() < messageUntil;
		Component text = hasMessage ? message : Component.translatable("consolecrafting.editor.help." + (carrying ? "carrying" : "choosing"));
		List<FormattedCharSequence> lines = font.split(text, TEXT_WIDTH);
		lines = lines.subList(0, Math.min(lines.size(), hasMessage ? MESSAGE_MAX_LINES : 2));
		int y = panel.top + HELP_Y;
		if (hasMessage) {
			graphics.fill(panel.left + 4, y - 3, panel.left + TabPanel.WIDTH - 4, panel.top + TabPanel.HEIGHT - 4,
					messageIsProblem ? PROBLEM_BACKGROUND : NEWS_BACKGROUND);
			y -= 1;
		}
		for (FormattedCharSequence line : lines) {
			graphics.drawString(font, line, panel.left + TEXT_X, y, hasMessage ? messageIsProblem ? PROBLEM_COLOR : NEWS_COLOR : TabPanel.TEXT_COLOR, false);
			y += font.lineHeight;
		}
	}

	private Optional<ItemStack> hoveredStack(TabSelection selection, int mouseX, int mouseY) {
		int slot = panel.slotAt(selection, mouseX, mouseY);
		int line = panel.lineAt(mouseY);
		if (slot < 0 || line != 0 && (slot != selection.slotIndex() || selection.variantCount() < 2)) {
			return Optional.empty();
		}
		return Optional.of((line == 0 ? selection.variantOf(slot) : selection.neighbour(line)).result());
	}
}
