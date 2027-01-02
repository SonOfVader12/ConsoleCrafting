package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.tabs.EditResult;
import io.github.sonofvader12.consolecrafting.tabs.Favorites;
import io.github.sonofvader12.consolecrafting.tabs.ResolvedTabs;
import io.github.sonofvader12.consolecrafting.tabs.TabDefinition;
import io.github.sonofvader12.consolecrafting.tabs.TabDraft;
import io.github.sonofvader12.consolecrafting.tabs.TabEditor;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

/** Everything about a whole tab. Ordinary buttons, whose changes go to the draft at once and to the files with the rest. */
final class TabOptionsScreen extends OverTableScreen {
	private static final int WIDTH = 300;
	private static final int HALF = 148;
	// Fits 240, Minecraft's smallest scaled window.
	private static final int HEIGHT = 228;
	private static final int ROW = 22;
	private static final int LABEL_COLOR = 0xFFA0A0A0;

	private final TabEditorScreen editorScreen;
	private final TabEditor editor;
	private final TabDraft draft;
	private final ResolvedTabs.Tab shownTab;
	private final String tab;
	/** The selected recipe, or null. */
	private final ItemStack selected;

	/** Kept after a resize, with what is typed and for an on-screen keyboard. */
	private EditBox name;
	/** What the tab goes back to while the name box is empty. */
	private String oldName;
	private Button icon;
	private Button left;
	private Button right;
	private Button hide;
	private Button reset;
	private Component status;
	private int top;

	TabOptionsScreen(TabEditorScreen editorScreen) {
		super(Component.translatable("consolecrafting.options.title"), editorScreen);
		this.editorScreen = editorScreen;
		editor = editorScreen.editor();
		draft = editor.draft();
		shownTab = editor.selection().tab();
		tab = shownTab.id();
		selected = editor.selection().variant().map(ResolvedTabs.Variant::result).orElse(null);
		status = Component.translatable(shownTab.automatic() ? "consolecrafting.options.automatic" : "consolecrafting.options.help");
	}

	@Override
	protected void init() {
		top = (height - HEIGHT) / 2;
		int x = (width - WIDTH) / 2;
		int y = top + 26;
		if (!shownTab.automatic()) {
			if (name == null) {
				name = new EditBox(font, WIDTH - 2, Button.DEFAULT_HEIGHT - 2, Component.translatable("consolecrafting.options.name"));
				name.setMaxLength(TabDefinition.MAX_NAME_LENGTH);
				oldName = definition().name();
				name.setValue(oldName);
				name.moveCursorToStart(false);
				name.setResponder(this::rename);
			}
			name.setPosition(x + 1, y + 1);
			addRenderableWidget(name);
			icon = addButton(x, y + ROW, WIDTH, selected == null ? Component.translatable("consolecrafting.options.icon.none")
					: Component.translatable("consolecrafting.options.icon", selected.getHoverName()), this::setIcon);
			left = addButton(x, y + 2 * ROW, HALF, Component.translatable("consolecrafting.options.left"), () -> move(-1));
			right = addButton(x + WIDTH - HALF, y + 2 * ROW, HALF, Component.translatable("consolecrafting.options.right"), () -> move(1));
			hide = addButton(x, y + 3 * ROW, HALF, Component.translatable("consolecrafting.options.hide"), this::askToHide);
			reset = addButton(x + WIDTH - HALF, y + 3 * ROW, HALF,
					Component.translatable(draft.isOwn(tab) ? "consolecrafting.options.delete" : "consolecrafting.options.reset"), this::askToReset);
			hide.setTooltip(Tooltip.create(Component.translatable("consolecrafting.options.hide.description")));
			reset.setTooltip(Tooltip.create(Component.translatable(draft.isOwn(tab)
					? "consolecrafting.options.delete.description" : "consolecrafting.options.reset.description")));
		}
		addButton(x, y + 4 * ROW, WIDTH, Component.translatable("consolecrafting.options.new"), () -> minecraft.setScreen(new NewTabScreen(this)));
		addButton(x + (WIDTH - 200) / 2, top + HEIGHT - Button.DEFAULT_HEIGHT, 200, CommonComponents.GUI_BACK, this::onClose);
		showWhatIsPossible();
	}

	private Button addButton(int x, int y, int width, Component label, Runnable action) {
		return addRenderableWidget(Button.builder(label, button -> action.run()).bounds(x, y, width, Button.DEFAULT_HEIGHT).build());
	}

	TabEditorScreen editorScreen() {
		return editorScreen;
	}

	ItemStack selected() {
		return selected;
	}

	private TabDefinition definition() {
		return draft.tab(tab).orElseThrow();
	}

	private void showWhatIsPossible() {
		if (shownTab.automatic()) {
			return;
		}
		icon.active = selected != null;
		left.active = editor.neighbour(tab, -1).isPresent();
		right.active = editor.neighbour(tab, 1).isPresent();
		hide.active = !definition().groups().isEmpty();
		reset.active = draft.canReset(tab);
	}

	/** Shows what came of an edit, and says it. */
	private void tell(EditResult result, Component done) {
		tell(result == EditResult.DONE ? done : TabTexts.problem(result));
	}

	private void tell(Component text) {
		status = text;
		showWhatIsPossible();
		minecraft.getNarrator().sayNow(text);
	}

	private void rename(String text) {
		EditResult result = draft.rename(tab, text);
		if (result == EditResult.NAME_BLANK) {
			// Otherwise the letter that was deleted last would stay as the name.
			draft.rename(tab, oldName);
		}
		if (result == EditResult.DONE || result == EditResult.UNCHANGED) {
			status = Component.translatable("consolecrafting.options.help");
			showWhatIsPossible();
		} else {
			tell(result, status);
		}
	}

	private void setIcon() {
		EditResult result = editor.selection().variant().map(variant -> draft.setIcon(tab, variant.itemId())).orElse(EditResult.NOT_THERE);
		tell(result, Component.translatable("consolecrafting.options.icon.done", selected.getHoverName()));
	}

	private void move(int by) {
		Optional<TabDefinition> next = editor.neighbour(tab, by);
		Optional<TabDefinition> behind = editor.neighbour(tab, 2 * by);
		EditResult result = editor.moveTabItself(tab, by);
		if (result == EditResult.NO_ROOM_BETWEEN_TABS) {
			tell(Component.translatable("consolecrafting.options.no_room", nameOr(next, "end"), nameOr(behind, "end")));
		} else {
			tell(result, Component.translatable("consolecrafting.options.moved", nameOr(editor.neighbour(tab, -1), "start"), nameOr(editor.neighbour(tab, 1), "end")));
		}
	}

	private static Component nameOr(Optional<TabDefinition> neighbour, String none) {
		return neighbour.<Component>map(other -> Component.literal(other.name())).orElse(Component.translatable("consolecrafting.options.moved." + none));
	}

	private void askToHide() {
		ask("hide", Component.translatable(tab.equals(Favorites.TAB_ID)
				? "consolecrafting.options.hide.favorites" : "consolecrafting.options.hide.question"), this::hide);
	}

	private void hide() {
		tell(draft.hideTab(tab), Component.translatable(draft.isOwn(tab)
				? "consolecrafting.options.hide.done.own" : "consolecrafting.options.hide.done"));
	}

	private void askToReset() {
		boolean own = draft.isOwn(tab);
		MutableComponent text = Component.translatable(!own ? "consolecrafting.options.reset.question"
				: tab.equals(Favorites.TAB_ID) ? "consolecrafting.options.delete.favorites" : "consolecrafting.options.delete.question");
		List<String> duplicates = draft.duplicatesOf(tab);
		if (!duplicates.isEmpty()) {
			text.append("\n\n").append(Component.translatable("consolecrafting.options.duplicate", TabTexts.list(duplicates)));
		}
		if (own && definition().groups().isEmpty() && duplicates.isEmpty()) {
			reset();
		} else {
			ask(own ? "delete" : "reset", text, this::reset);
		}
	}

	private void reset() {
		boolean own = draft.isOwn(tab);
		String deletedName = definition().name();
		EditResult result = draft.resetTab(tab);
		if (own && result == EditResult.DONE) {
			editor.update();
			minecraft.setScreen(editorScreen);
			editorScreen.showNews(Component.translatable("consolecrafting.options.delete.done", TabTexts.shortName(deletedName)));
			return;
		}
		tell(result, Component.translatable("consolecrafting.options.reset.done"));
		// This comes back to rename, which shows the help again.
		Component done = status;
		oldName = definition().name();
		name.setValue(oldName);
		status = done;
	}

	private void ask(String what, Component text, Runnable action) {
		minecraft.setScreen(new QuestionScreen(this, Component.translatable("consolecrafting.options." + what + ".title", definition().name()), text, 1,
				new QuestionScreen.Answer("consolecrafting.options." + what, () -> {
					minecraft.setScreen(this);
					action.run();
				}),
				new QuestionScreen.Answer(CommonComponents.GUI_CANCEL, () -> minecraft.setScreen(this))));
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		int x = (width - WIDTH) / 2;
		TabPanel shortener = new TabPanel(font, width, height);
		Component heading = Component.translatable("consolecrafting.options.title.tab", shownTab.automatic() ? shownTab.name() : definition().name());
		graphics.drawCenteredString(font, shortener.shorten(heading.getString(), WIDTH), width / 2, top, 0xFFFFFFFF);
		if (!shownTab.automatic()) {
			graphics.drawString(font, Component.translatable("consolecrafting.options.name"), x, top + 15, LABEL_COLOR);
		}
		new MultiLineTextWidget(x, top + 26 + 5 * ROW + 2, status, font).setMaxWidth(WIDTH).setMaxRows(5).render(graphics, mouseX, mouseY, partialTick);
	}
}
