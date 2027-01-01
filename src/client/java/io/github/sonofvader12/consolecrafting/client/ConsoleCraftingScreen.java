package io.github.sonofvader12.consolecrafting.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.sonofvader12.consolecrafting.craft.CraftPlanner;
import io.github.sonofvader12.consolecrafting.craft.CraftStatus;
import io.github.sonofvader12.consolecrafting.tabs.HeldKeys;
import io.github.sonofvader12.consolecrafting.tabs.RecipeSearch;
import io.github.sonofvader12.consolecrafting.tabs.ResolvedTabs;
import io.github.sonofvader12.consolecrafting.tabs.TabSelection;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.lwjgl.glfw.GLFW;

/**
 * Tabs on top, a row of recipes whose variants scroll up and down, and below that the ingredients and inventory.
 * Search results from every tab can take the place of the row, and then the tab of the selected one is raised.
 * Only asks the server to craft; what it shows as craftable is a prediction.
 */
public class ConsoleCraftingScreen extends Screen implements MenuAccess<CraftingMenu> {
	private static final ResourceLocation PANEL = ResourceLocation.withDefaultNamespace("textures/gui/demo_background.png");
	private static final int PANEL_TEXTURE_WIDTH = 248;
	private static final int PANEL_TEXTURE_HEIGHT = 166;
	private static final ResourceLocation CRAFTING_TABLE = ResourceLocation.withDefaultNamespace("textures/gui/container/crafting_table.png");
	private static final ResourceLocation SLOT = ResourceLocation.withDefaultNamespace("container/slot");
	private static final ResourceLocation SELECTION = ResourceLocation.withDefaultNamespace("hud/hotbar_selection");
	private static final String TAB_SPRITE = "container/creative_inventory/tab_top_";

	// Fits Minecraft's smallest scaled window, 320x240, including the tabs above and the button below.
	private static final int WIDTH = 300;
	private static final int HEIGHT = 176;
	private static final int TABS_ABOVE = 28;
	private static final int BUTTON_BELOW = 24;
	private static final int BOTTOM_BUTTON_WIDTH = 110;

	private static final int TAB_SPACING = 27;
	private static final int TAB_WIDTH = 26;
	private static final int TAB_HEIGHT = 32;
	private static final int VISIBLE_TABS = 10;
	/** Centres the tabs, which leaves room on both sides for the arrows and a controller's button icons. */
	private static final int TABS_X = (WIDTH - VISIBLE_TABS * TAB_SPACING) / 2;
	private static final int TAB_HINT_SIZE = 16;
	private static final int TAB_HINT_GAP = 2;
	private static final int SLOT_SIZE = 18;
	private static final int VISIBLE_SLOTS = 14;
	private static final int ROW_X = 24;
	private static final int ROW_Y = 37;
	private static final int GRID_X = 8;
	private static final int GRID_Y = 91;
	private static final int INVENTORY_X = 130;
	private static final int INVENTORY_Y = 91;
	private static final int HOTBAR_Y = 149;

	// Between the selected tab, which covers the panel's edge, and the variant above the selected slot.
	private static final int SEARCH_WIDTH = 96;
	private static final int SEARCH_HEIGHT = 13;
	private static final int SEARCH_X = WIDTH - 8 - SEARCH_WIDTH;
	private static final int SEARCH_Y = 5;
	private static final int SEARCH_HINT_X = SEARCH_X - 2 - 16;
	private static final int SEARCH_MAX_LENGTH = 64;

	/** Keys that could craft or close if they are still held from before this screen came up. */
	private static final int[] KEYS_TO_RELEASE = {InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER,
			InputConstants.KEY_SPACE, InputConstants.KEY_ESCAPE};

	private static final int TEXT_COLOR = 0xFF404040;
	private static final int GREYED_OUT = 0xB08B8B8B;
	private static final int MISSING_BEHIND = 0x80FF0000;
	private static final int MISSING_IN_FRONT = 0x60FF8080;
	private static final int INGREDIENT_CYCLE_MILLIS = 1000;

	private static final int MESSAGE_MILLIS = 4000;
	private static final int MESSAGE_MAX_LINES = 3;
	private static final int MESSAGE_BOTTOM = 18;
	private static final int MESSAGE_COLOR = 0xFFFF9090;
	private static final int MESSAGE_BACKGROUND = 0xFF200000;

	private static String lastTab = "";

	private final CraftingMenu menu;
	private final Map<ResourceLocation, CraftStatus> statuses = new HashMap<>();
	private List<ItemStack> knownInventory = List.of();
	private ResolvedTabs knownTabs;
	private TabSelection selection;
	private final HeldKeys heldKeys = new HeldKeys();
	/** Kept when the widgets are rebuilt, because an on-screen keyboard on top of this screen holds on to it. */
	private EditBox searchBox;
	private String searchedText = "";
	/** Null until the first search in these tabs and this language. */
	private RecipeSearch recipeSearch;
	private Language knownLanguage;
	private List<CraftPlanner.Cell> ingredients = List.of();
	private Button craftButton;
	private Button regularGridButton;
	private Button settingsButton;
	private int left;
	private int top;

	/** What the server was last asked for, which may no longer be selected when its answer arrives. */
	private ResolvedTabs.Variant requested;
	private Component message = Component.empty();
	private long messageUntil;

	private ItemStack hovered = ItemStack.EMPTY;
	/** Extra tooltip lines about the hovered ingredient. */
	private List<Component> hoveredProblem = List.of();

	ConsoleCraftingScreen(CraftingMenu menu, Component title) {
		super(title);
		this.menu = menu;
	}

	@Override
	public CraftingMenu getMenu() {
		return menu;
	}

	@Override
	protected void init() {
		left = (width - WIDTH) / 2;
		top = (height - TABS_ABOVE - HEIGHT - BUTTON_BELOW) / 2 + TABS_ABOVE;
		craftButton = addRenderableWidget(Button.builder(Component.empty(), button -> requestCraft())
				.bounds(left + GRID_X, top + 149, 114, 18).build());
		regularGridButton = addRenderableWidget(Button.builder(Component.translatable("consolecrafting.screen.regular_grid"),
				button -> openRegularGrid()).bounds(left + WIDTH - BOTTOM_BUTTON_WIDTH, top + HEIGHT + 4, BOTTOM_BUTTON_WIDTH, 20).build());
		settingsButton = addRenderableWidget(Button.builder(Component.translatable("consolecrafting.screen.settings"),
				button -> openSettings()).bounds(left, top + HEIGHT + 4, BOTTOM_BUTTON_WIDTH, 20).build());
		if (searchBox == null) {
			searchBox = new EditBox(font, SEARCH_WIDTH, SEARCH_HEIGHT, Component.translatable("consolecrafting.screen.search"));
			searchBox.setMaxLength(SEARCH_MAX_LENGTH);
			searchBox.setHint(Component.translatable("consolecrafting.screen.search.hint").withStyle(ChatFormatting.GRAY));
			searchBox.setResponder(this::searchFor);
		}
		searchBox.setPosition(left + SEARCH_X, top + SEARCH_Y);
		addRenderableWidget(searchBox);
		refresh();
		if (selection != null) {
			// This also runs after a resize or a visit to the settings, when nothing else would label the new button.
			showSelected();
		}
	}

	/** The arrow keys and Tab select recipes here, so no button may take the focus and show itself as selected. */
	@Override
	protected void setInitialFocus() {
	}

	@Override
	protected void rebuildWidgets() {
		boolean typing = isTyping();
		super.rebuildWidgets();
		if (typing) {
			setFocused(searchBox);
		}
	}

	/** Runs when the screen opens and when it comes back from the settings. */
	@Override
	public void added() {
		// What happened to the keys meanwhile went to another screen.
		heldKeys.clear();
		long window = Minecraft.getInstance().getWindow().getWindow();
		for (int key : KEYS_TO_RELEASE) {
			if (InputConstants.isKeyDown(window, key)) {
				heldKeys.press(key);
			}
		}
		heldKeys.spend();
	}

	void openRegularGrid() {
		onceOnTop(() -> CraftingScreenSwap.openVanilla(menu, title));
	}

	void openSettings() {
		onceOnTop(() -> minecraft.setScreen(new SettingsScreen(this)));
	}

	/** An on-screen keyboard passes clicks on to this screen and then puts it back, over anything the click opened. */
	private void onceOnTop(Runnable open) {
		if (minecraft.screen == this) {
			open.run();
			return;
		}
		minecraft.tell(() -> {
			if (minecraft.screen == this) {
				open.run();
			}
		});
	}

	Button craftButton() {
		return craftButton;
	}

	Button regularGridButton() {
		return regularGridButton;
	}

	Button settingsButton() {
		return settingsButton;
	}

	EditBox searchBox() {
		return searchBox;
	}

	HeldKeys heldKeys() {
		return heldKeys;
	}

	// Free spaces for input hints.

	ScreenRectangle searchHintArea() {
		return new ScreenRectangle(left + SEARCH_HINT_X, top + SEARCH_Y, 16, SEARCH_HEIGHT);
	}

	ScreenRectangle closeHintArea() {
		return new ScreenRectangle(left + BOTTOM_BUTTON_WIDTH, top + HEIGHT + 4, WIDTH - 2 * BOTTOM_BUTTON_WIDTH, 20);
	}

	ScreenRectangle previousTabHintArea() {
		return tabHintArea(left + TABS_X - TAB_HINT_GAP - TAB_HINT_SIZE);
	}

	ScreenRectangle nextTabHintArea() {
		return tabHintArea(left + TABS_X + (VISIBLE_TABS - 1) * TAB_SPACING + TAB_WIDTH + TAB_HINT_GAP);
	}

	/** Level with the tab icons, below the arrows. */
	private ScreenRectangle tabHintArea(int x) {
		return new ScreenRectangle(x, top - 19, TAB_HINT_SIZE, TAB_HINT_SIZE);
	}

	/** @return false once the table was closed by the server, or the player died or was replaced */
	boolean isStillOpen() {
		return minecraft.player.isAlive() && !minecraft.player.isRemoved() && minecraft.player.containerMenu == menu;
	}

	@Override
	public void tick() {
		if (!minecraft.player.isAlive() || minecraft.player.isRemoved()) {
			minecraft.player.closeContainer();
			return;
		}
		refresh();
	}

	/** @param reason empty if only the server's version of the mod knows it */
	void showRefusal(Optional<CraftStatus> reason, Component text) {
		refresh();
		// Holding Enter always asks a few times too often, because the last crafts are not back yet when the
		// ingredients run out. The craft button explains that already, so a message would only be noise.
		if (reason.isPresent() && reason.equals(Optional.ofNullable(requested).or(selection::variant).map(this::status))) {
			return;
		}
		message = text;
		messageUntil = Util.getMillis() + MESSAGE_MILLIS;
		minecraft.getNarrator().sayNow(text);
	}

	/** The refusal on show, if any. */
	Optional<Component> currentMessage() {
		return Util.getMillis() < messageUntil ? Optional.of(message) : Optional.empty();
	}

	/** Follows changes to the inventory and tabs, which the server can make at any time. */
	private void refresh() {
		List<ItemStack> inventory = minecraft.player.getInventory().items;
		boolean inventoryChanged = !ItemStack.listMatches(knownInventory, inventory);
		if (inventoryChanged) {
			knownInventory = inventory.stream().map(ItemStack::copy).toList();
			statuses.clear();
		}

		TabSelection earlier = selection;
		Optional<ResourceLocation> earlierRecipe = earlier == null ? Optional.empty() : selectedRecipe();
		ResolvedTabs tabs = ClientTabs.current();
		boolean tabsChanged = tabs != knownTabs;
		if (tabsChanged) {
			if (tabs.tabs().isEmpty()) {
				return;
			}
			knownTabs = tabs;
			statuses.clear();
			selection = new TabSelection(tabs, VISIBLE_TABS, VISIBLE_SLOTS, this::isCraftable);
			selection.selectTab(lastTab);
			if (earlier != null) {
				// The server reloaded while the screen is open, perhaps while the player is holding Enter.
				selection.restore(earlier);
			}
		}
		// A different object after every change of language or resource packs, and both can change names.
		boolean namesChanged = Language.getInstance() != knownLanguage;
		knownLanguage = Language.getInstance();
		if (tabsChanged || namesChanged) {
			recipeSearch = null;
			if (earlier != null && earlier.isSearching()) {
				selection.updateResults(find(searchedText), earlierRecipe);
			}
		}
		if (earlier != null && !selectedRecipe().equals(earlierRecipe)) {
			heldKeys.spend();
		}
		if (inventoryChanged || tabsChanged || namesChanged || ingredients.isEmpty()) {
			showSelected();
		}
	}

	private Optional<ResourceLocation> selectedRecipe() {
		return selection.variant().map(ResolvedTabs.Variant::recipeId);
	}

	private List<ResolvedTabs.Slot> find(String text) {
		if (recipeSearch == null) {
			recipeSearch = new RecipeSearch(knownTabs, variant -> variant.result().getHoverName().getString());
		}
		return recipeSearch.find(text);
	}

	private void showSelected() {
		if (selection.variant().isEmpty()) {
			ingredients = List.of();
			craftButton.active = false;
			craftButton.setMessage(Component.translatable("consolecrafting.screen.nothing_selected"));
			return;
		}
		ResolvedTabs.Variant variant = selection.variant().get();
		CraftingRecipe recipe = recipe(variant);
		ingredients = recipe == null ? List.of() : CraftPlanner.preview(recipe, knownInventory);
		CraftStatus status = status(variant);
		craftButton.active = status == CraftStatus.CRAFTED;
		craftButton.setMessage(Component.translatable("consolecrafting.screen." + switch (status) {
			case CRAFTED -> "craft";
			case MISSING_INGREDIENTS -> "missing_ingredients";
			case NO_ROOM -> "no_room";
			case RECIPE_LOCKED -> "locked";
			default -> "unavailable";
		}));
	}

	private void selectionChanged() {
		lastTab = selection.tab().id();
		showSelected();
		triggerImmediateNarration(true);
	}

	private CraftingRecipe recipe(ResolvedTabs.Variant variant) {
		return minecraft.player.connection.getRecipeManager().byKey(variant.recipeId())
				.map(holder -> holder.value() instanceof CraftingRecipe recipe ? recipe : null).orElse(null);
	}

	private boolean isCraftable(ResolvedTabs.Variant variant) {
		return status(variant) == CraftStatus.CRAFTED;
	}

	private CraftStatus status(ResolvedTabs.Variant variant) {
		return statuses.computeIfAbsent(variant.recipeId(), id -> {
			CraftingRecipe recipe = recipe(variant);
			if (recipe == null) {
				return CraftStatus.UNKNOWN_RECIPE;
			}
			if (minecraft.player.getDoLimitedCrafting() && !minecraft.player.getRecipeBook().contains(id)) {
				return CraftStatus.RECIPE_LOCKED;
			}
			return CraftPlanner.plan(recipe, knownInventory, minecraft.level, minecraft.level.registryAccess()).status();
		});
	}

	private void requestCraft() {
		selection.variant().filter(this::isCraftable).ifPresent(variant -> {
			requested = variant;
			CraftRequestSender.requestCraft(variant.recipeId());
		});
	}

	void requestCraftWithSound() {
		if (selection.variant().filter(this::isCraftable).isPresent()) {
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
			requestCraft();
		}
	}

	// --- Search ---

	/** While typing, keys belong to the search box. Otherwise they control the recipes, or the results if there is a search. */
	boolean isTyping() {
		return getFocused() == searchBox;
	}

	/** Nothing held carries over, so the key that gets here types nothing. */
	void startTyping() {
		heldKeys.spend();
		setFocused(searchBox);
	}

	/** Keeps the search. Nothing held carries over, so the key that gets here does not craft, close or change tab. */
	void stopTyping() {
		if (!isTyping()) {
			return;
		}
		heldKeys.spend();
		setFocused(null);
		if (!RecipeSearch.isSearch(searchBox.getValue())) {
			// Spaces alone would look like an empty box without its hint.
			searchBox.setValue("");
		}
	}

	/** Browsing the results ends where the selected one lives. Typing ends where the player was before the search. */
	private void endSearch() {
		if (!isTyping()) {
			selection.goToResult();
		}
		clearSearchBox();
		selectionChanged();
	}

	/** Leaves the search too, unless the selection already has. */
	private void clearSearchBox() {
		if (isTyping() || !searchBox.getValue().isEmpty()) {
			heldKeys.spend();
			setFocused(null);
			searchBox.setValue("");
		}
	}

	/** Called by the search box after every change. */
	private void searchFor(String text) {
		String stripped = text.strip();
		if (stripped.equals(searchedText)) {
			return;
		}
		searchedText = stripped;
		if (RecipeSearch.isSearch(stripped)) {
			selection.showResults(find(stripped));
		} else {
			selection.leaveSearch();
		}
		showSelected();
	}

	// --- Input ---

	@Override
	public boolean keyPressed(int key, int scanCode, int modifiers) {
		if (!heldKeys.press(key)) {
			return true;
		}
		if (isTyping()) {
			return keyPressedWhileTyping(key, scanCode, modifiers);
		}
		if (key == InputConstants.KEY_F && isShortcut(modifiers)) {
			searchBox.moveCursorToEnd(false);
			startTyping();
		} else if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER || key == InputConstants.KEY_SPACE) {
			requestCraftWithSound();
		} else if (key == InputConstants.KEY_TAB) {
			moveTab(hasShiftDown() ? -1 : 1);
		} else if (key == InputConstants.KEY_PAGEUP) {
			moveTab(-1);
		} else if (key == InputConstants.KEY_PAGEDOWN) {
			moveTab(1);
		} else if (key == InputConstants.KEY_LEFT || minecraft.options.keyLeft.matches(key, scanCode)) {
			moveSlot(-1);
		} else if (key == InputConstants.KEY_RIGHT || minecraft.options.keyRight.matches(key, scanCode)) {
			moveSlot(1);
		} else if (key == InputConstants.KEY_UP || minecraft.options.keyUp.matches(key, scanCode)) {
			moveVariant(-1);
		} else if (key == InputConstants.KEY_DOWN || minecraft.options.keyDown.matches(key, scanCode)) {
			moveVariant(1);
		} else if (minecraft.options.keyInventory.matches(key, scanCode)) {
			close();
		} else {
			return super.keyPressed(key, scanCode, modifiers);
		}
		return true;
	}

	/** Uses up every key, so that none of them does what it does on the rest of the screen. */
	private boolean keyPressedWhileTyping(int key, int scanCode, int modifiers) {
		switch (key) {
			case InputConstants.KEY_ESCAPE -> onClose();
			case InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER, InputConstants.KEY_TAB, InputConstants.KEY_DOWN -> {
				stopTyping();
				triggerImmediateNarration(true);
			}
			case InputConstants.KEY_PAGEUP -> moveTab(-1);
			case InputConstants.KEY_PAGEDOWN -> moveTab(1);
			default -> searchBox.keyPressed(key, scanCode, modifiers);
		}
		return true;
	}

	/** Ctrl, or Cmd on a Mac. Not AltGr, which arrives as Ctrl and Alt. */
	private static boolean isShortcut(int modifiers) {
		int shortcut = Minecraft.ON_OSX ? GLFW.GLFW_MOD_SUPER : GLFW.GLFW_MOD_CONTROL;
		return (modifiers & (GLFW.GLFW_MOD_SUPER | GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SHIFT)) == shortcut;
	}

	@Override
	public boolean keyReleased(int key, int scanCode, int modifiers) {
		heldKeys.release(key);
		return super.keyReleased(key, scanCode, modifiers);
	}

	@Override
	public boolean charTyped(char character, int modifiers) {
		if (heldKeys.isLatestSpent()) {
			return true;
		}
		// By character, because which key makes a slash depends on the keyboard layout.
		if (!isTyping() && character == '/') {
			searchBox.moveCursorToEnd(false);
			startTyping();
			return true;
		}
		return super.charTyped(character, modifiers);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (!searchBox.isMouseOver(mouseX, mouseY)) {
			stopTyping();
		} else if (button == InputConstants.MOUSE_BUTTON_LEFT) {
			startTyping();
		} else if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
			if (isTyping()) {
				searchBox.setValue("");
			} else if (selection.isSearching()) {
				endSearch();
			}
			return true;
		}
		if (super.mouseClicked(mouseX, mouseY, button)) {
			return true;
		}
		if (button != InputConstants.MOUSE_BUTTON_LEFT) {
			return false;
		}
		int tab = tabAt(mouseX, mouseY);
		if (tab >= 0) {
			selection.selectTab(tab);
			clearSearchBox();
			selectionChanged();
			return true;
		}
		int slot = slotAt(mouseX, mouseY);
		if (slot < 0) {
			return false;
		}
		int line = lineAt(mouseY);
		if (line == 0 && slot == selection.slotIndex()) {
			requestCraftWithSound();
		} else if (line == 0) {
			selection.selectSlot(slot);
			selectionChanged();
		} else if (slot == selection.slotIndex()) {
			moveVariant(line);
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int step = scrollY > 0 ? -1 : 1;
		if (scrollY == 0) {
			return false;
		}
		if (mouseY < top) {
			moveTab(step);
		} else if (slotAt(mouseX, mouseY) == selection.slotIndex() && selection.variantCount() > 1) {
			moveVariant(step);
		} else {
			moveSlot(step);
		}
		return true;
	}

	void moveTab(int by) {
		selection.moveTab(by);
		clearSearchBox();
		selectionChanged();
	}

	void moveSlot(int by) {
		selection.moveSlot(by);
		selectionChanged();
	}

	void moveVariant(int by) {
		selection.moveVariant(by);
		selectionChanged();
	}

	/** @return the tab under the mouse, or -1 */
	private int tabAt(double mouseX, double mouseY) {
		if (mouseY < top - TABS_ABOVE || mouseY >= top || mouseX < left + TABS_X) {
			return -1;
		}
		int column = (int) (mouseX - left - TABS_X) / TAB_SPACING;
		int tab = selection.firstTab() + column;
		return column < VISIBLE_TABS && tab < selection.tabs().size() ? tab : -1;
	}

	/** @return the slot whose column is under the mouse, on any of the three lines, or -1 */
	private int slotAt(double mouseX, double mouseY) {
		if (mouseX < left + ROW_X || Math.abs(lineAt(mouseY)) > 1) {
			return -1;
		}
		int column = (int) (mouseX - left - ROW_X) / SLOT_SIZE;
		int slot = selection.firstSlot() + column;
		return column < VISIBLE_SLOTS && slot < selection.slots().size() ? slot : -1;
	}

	/** @return 0 on the recipe row, -1 on the variant above it, 1 on the variant below it */
	private int lineAt(double mouseY) {
		return (int) Math.floor((mouseY - top - ROW_Y) / SLOT_SIZE);
	}

	/** Esc and Controlify's virtual mouse come here. Leaves the search first, if there is one. */
	@Override
	public void onClose() {
		if (isTyping() || selection.isSearching()) {
			endSearch();
		} else {
			close();
		}
	}

	/** Leaves the table. */
	void close() {
		minecraft.player.closeContainer();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void updateNarrationState(NarrationElementOutput output) {
		MutableComponent shown = Component.empty().append(rowName()).append(", ");
		selection.variant().map(ResolvedTabs.Variant::result).ifPresentOrElse(
				result -> shown.append(result.getCount() + " ").append(result.getHoverName()).append(", ").append(craftButton.getMessage()),
				() -> shown.append(Component.translatable("consolecrafting.screen.search.no_matches")));
		if (isTyping()) {
			searchBox.updateNarration(output);
			output.add(NarratedElementType.HINT, shown);
		} else {
			output.add(NarratedElementType.TITLE, shown);
		}
	}

	// --- Drawing ---

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		renderTransparentBackground(graphics);
		for (int tab = selection.firstTab(); tab < lastVisibleTab(); tab++) {
			if (tab != selection.litTab()) {
				drawTab(graphics, tab);
			}
		}
		drawPanel(graphics);
		if (selection.litTab() != TabSelection.NO_TAB) {
			// After the panel, so the selected tab covers its edge.
			drawTab(graphics, selection.litTab());
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		hovered = ItemStack.EMPTY;
		hoveredProblem = List.of();

		drawHeader(graphics);
		drawRow(graphics, mouseX, mouseY);
		drawIngredients(graphics, mouseX, mouseY);
		drawInventory(graphics, mouseX, mouseY);
		drawMessage(graphics);

		int tab = tabAt(mouseX, mouseY);
		if (tab >= 0) {
			graphics.renderTooltip(font, Component.literal(selection.tabs().get(tab).name()), mouseX, mouseY);
		} else if (!hovered.isEmpty()) {
			List<Component> lines = new ArrayList<>(getTooltipFromItem(minecraft, hovered));
			lines.addAll(1, hoveredProblem);
			graphics.renderTooltip(font, lines, hovered.getTooltipImage(), mouseX, mouseY);
		}
	}

	/** Covers the tab's name and the search box. Text too long for one line grows upwards over the tabs, never down over the recipes. */
	private void drawMessage(GuiGraphics graphics) {
		if (currentMessage().isEmpty()) {
			return;
		}
		List<FormattedCharSequence> lines = font.split(message, WIDTH - 16);
		lines = lines.subList(0, Math.min(lines.size(), MESSAGE_MAX_LINES));
		int bottom = top + MESSAGE_BOTTOM;
		int y = bottom - 2 - lines.size() * font.lineHeight;
		graphics.pose().pushPose();
		// Above the tab icons, below tooltips.
		graphics.pose().translate(0, 0, 300);
		graphics.fill(left + 4, y - 3, left + WIDTH - 4, bottom, MESSAGE_BACKGROUND);
		for (FormattedCharSequence line : lines) {
			graphics.drawCenteredString(font, line, left + WIDTH / 2, y, MESSAGE_COLOR);
			y += font.lineHeight;
		}
		graphics.pose().popPose();
	}

	private int lastVisibleTab() {
		return Math.min(selection.firstTab() + VISIBLE_TABS, selection.tabs().size());
	}

	private void drawTab(GuiGraphics graphics, int tab) {
		int column = tab - selection.firstTab();
		int x = left + TABS_X + column * TAB_SPACING;
		int y = top - TABS_ABOVE;
		// Sprite 1 would only fit a tab at the panel's left edge.
		String state = tab == selection.litTab() ? "selected_2" : "unselected_2";
		graphics.blitSprite(ResourceLocation.withDefaultNamespace(TAB_SPRITE + state), x, y, TAB_WIDTH, TAB_HEIGHT);
		graphics.renderItem(selection.tabs().get(tab).icon(), x + 5, y + 9);
	}

	/** Built from the corners of a smaller vanilla panel, whose middle is plain. */
	private void drawPanel(GuiGraphics graphics) {
		int halfWidth = WIDTH / 2;
		int halfHeight = HEIGHT / 2;
		int u = PANEL_TEXTURE_WIDTH - halfWidth;
		int v = PANEL_TEXTURE_HEIGHT - halfHeight;
		graphics.blit(PANEL, left, top, 0, 0, halfWidth, halfHeight);
		graphics.blit(PANEL, left + halfWidth, top, u, 0, halfWidth, halfHeight);
		graphics.blit(PANEL, left, top + halfHeight, 0, v, halfWidth, halfHeight);
		graphics.blit(PANEL, left + halfWidth, top + halfHeight, u, v, halfWidth, halfHeight);
	}

	private void drawHeader(GuiGraphics graphics) {
		int nameEnd = SEARCH_HINT_X - 4;
		if (selection.variantCount() > 1) {
			String position = (selection.variantIndex() + 1) + "/" + selection.variantCount();
			nameEnd -= font.width(position);
			graphics.drawString(font, position, left + nameEnd, top + 7, TEXT_COLOR, false);
			nameEnd -= 6;
		}
		graphics.drawString(font, shorten(rowName().getString(), nameEnd - 8), left + 8, top + 7, TEXT_COLOR, false);
		if (selection.firstTab() > 0) {
			drawTabArrow(graphics, "<", previousTabHintArea());
		}
		if (lastVisibleTab() < selection.tabs().size()) {
			drawTabArrow(graphics, ">", nextTabHintArea());
		}
	}

	private Component rowName() {
		if (selection.litTab() == TabSelection.NO_TAB) {
			return Component.translatable("consolecrafting.screen.search.results");
		}
		String tab = selection.tabs().get(selection.litTab()).name();
		return selection.isSearching() ? Component.translatable("consolecrafting.screen.search.results_in", tab) : Component.literal(tab);
	}

	private void drawTabArrow(GuiGraphics graphics, String arrow, ScreenRectangle hintArea) {
		graphics.drawCenteredString(font, arrow, hintArea.left() + TAB_HINT_SIZE / 2, hintArea.top() - 8, 0xFFFFFFFF);
	}

	private void drawRow(GuiGraphics graphics, int mouseX, int mouseY) {
		int y = top + ROW_Y;
		if (selection.slots().isEmpty()) {
			String text = shorten(Component.translatable("consolecrafting.screen.search.no_matches").getString(), VISIBLE_SLOTS * SLOT_SIZE);
			graphics.drawString(font, text, left + (WIDTH - font.width(text)) / 2, y + 5, TEXT_COLOR, false);
			return;
		}
		int last = Math.min(selection.firstSlot() + VISIBLE_SLOTS, selection.slots().size());
		for (int slot = selection.firstSlot(); slot < last; slot++) {
			drawVariant(graphics, selection.variantOf(slot), slotX(slot), y, mouseX, mouseY);
		}
		if (selection.firstSlot() > 0) {
			graphics.drawString(font, "<", left + ROW_X - 9, y + 5, TEXT_COLOR, false);
		}
		if (last < selection.slots().size()) {
			graphics.drawString(font, ">", left + ROW_X + VISIBLE_SLOTS * SLOT_SIZE + 4, y + 5, TEXT_COLOR, false);
		}

		int selectedX = slotX(selection.slotIndex());
		if (selection.variantCount() > 1) {
			drawVariant(graphics, selection.neighbour(-1), selectedX, y - SLOT_SIZE, mouseX, mouseY);
			drawVariant(graphics, selection.neighbour(1), selectedX, y + SLOT_SIZE, mouseX, mouseY);
		}
		graphics.pose().pushPose();
		// Above the neighbouring items.
		graphics.pose().translate(0, 0, 250);
		graphics.blitSprite(SELECTION, selectedX - 3, y - 3, 24, 23);
		graphics.pose().popPose();
	}

	private int slotX(int slot) {
		return left + ROW_X + (slot - selection.firstSlot()) * SLOT_SIZE;
	}

	private void drawVariant(GuiGraphics graphics, ResolvedTabs.Variant variant, int x, int y, int mouseX, int mouseY) {
		drawStack(graphics, variant.result(), x, y, mouseX, mouseY);
		if (!isCraftable(variant)) {
			graphics.fill(RenderType.guiGhostRecipeOverlay(), x + 1, y + 1, x + 17, y + 17, GREYED_OUT);
		}
	}

	private void drawIngredients(GuiGraphics graphics, int mouseX, int mouseY) {
		ItemStack result = selection.variant().map(ResolvedTabs.Variant::result).orElse(ItemStack.EMPTY);
		graphics.drawString(font, shorten(result.isEmpty() ? "" : result.getHoverName().getString(), INVENTORY_X - GRID_X - 6),
				left + GRID_X, top + GRID_Y - 11, TEXT_COLOR, false);

		for (int position = 0; position < 9; position++) {
			graphics.blitSprite(SLOT, left + GRID_X + position % 3 * SLOT_SIZE, top + GRID_Y + position / 3 * SLOT_SIZE, SLOT_SIZE, SLOT_SIZE);
		}
		for (CraftPlanner.Cell cell : ingredients) {
			int x = left + GRID_X + cell.position() % 3 * SLOT_SIZE;
			int y = top + GRID_Y + cell.position() / 3 * SLOT_SIZE;
			boolean missing = cell.supplied().isEmpty();
			ItemStack shown = !missing ? cell.supplied() : cell.kept().isEmpty() ? exampleOf(cell) : cell.kept();
			if (missing) {
				graphics.fill(x + 1, y + 1, x + 17, y + 17, MISSING_BEHIND);
			}
			graphics.renderItem(shown, x + 1, y + 1);
			if (missing) {
				graphics.fill(RenderType.guiGhostRecipeOverlay(), x + 1, y + 1, x + 17, y + 17, MISSING_IN_FRONT);
			}
			if (isOver(x, y, mouseX, mouseY)) {
				hovered = shown;
				hoveredProblem = problemWith(cell);
			}
		}

		graphics.blit(CRAFTING_TABLE, left + GRID_X + 59, top + GRID_Y + 20, 90, 35, 22, 15);
		int resultX = left + GRID_X + 86;
		int resultY = top + GRID_Y + 14;
		graphics.blit(CRAFTING_TABLE, resultX, resultY, 119, 30, 26, 26);
		graphics.renderItem(result, resultX + 5, resultY + 5);
		graphics.renderItemDecorations(font, result, resultX + 5, resultY + 5);
		if (isOver(resultX + 4, resultY + 4, mouseX, mouseY)) {
			hovered = result;
		}
	}

	private static List<Component> problemWith(CraftPlanner.Cell cell) {
		if (!cell.supplied().isEmpty()) {
			return List.of();
		}
		return cell.kept().isEmpty() ? List.of(problemLine("missing")) : List.of(problemLine("kept"), problemLine("kept.reason"));
	}

	private static Component problemLine(String key) {
		return Component.translatable("consolecrafting.screen." + key).withStyle(ChatFormatting.RED);
	}

	private String shorten(String text, int maxWidth) {
		return font.width(text) <= maxWidth ? text : font.plainSubstrByWidth(text, maxWidth - font.width("...")) + "...";
	}

	/** Cycles through everything that would do. */
	private static ItemStack exampleOf(CraftPlanner.Cell cell) {
		ItemStack[] options = cell.ingredient().getItems();
		return options.length == 0 ? ItemStack.EMPTY : options[(int) (Util.getMillis() / INGREDIENT_CYCLE_MILLIS % options.length)];
	}

	/** For reference only: items are moved in the regular screens. */
	private void drawInventory(GuiGraphics graphics, int mouseX, int mouseY) {
		graphics.drawString(font, minecraft.player.getInventory().getDisplayName(), left + INVENTORY_X, top + INVENTORY_Y - 11, TEXT_COLOR, false);
		for (int slot = 0; slot < knownInventory.size(); slot++) {
			// The first nine are the hotbar, which goes at the bottom.
			int y = slot < 9 ? HOTBAR_Y : INVENTORY_Y + (slot / 9 - 1) * SLOT_SIZE;
			drawStack(graphics, knownInventory.get(slot), left + INVENTORY_X + slot % 9 * SLOT_SIZE, top + y, mouseX, mouseY);
		}
	}

	private void drawStack(GuiGraphics graphics, ItemStack stack, int x, int y, int mouseX, int mouseY) {
		graphics.blitSprite(SLOT, x, y, SLOT_SIZE, SLOT_SIZE);
		graphics.renderItem(stack, x + 1, y + 1);
		graphics.renderItemDecorations(font, stack, x + 1, y + 1);
		if (isOver(x, y, mouseX, mouseY)) {
			hovered = stack;
		}
	}

	private static boolean isOver(int x, int y, int mouseX, int mouseY) {
		return mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= y && mouseY < y + SLOT_SIZE;
	}
}
