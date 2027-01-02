package io.github.sonofvader12.consolecrafting.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.sonofvader12.consolecrafting.craft.CraftPlanner;
import io.github.sonofvader12.consolecrafting.craft.CraftStatus;
import io.github.sonofvader12.consolecrafting.tabs.EditResult;
import io.github.sonofvader12.consolecrafting.tabs.FavoriteResult;
import io.github.sonofvader12.consolecrafting.tabs.HeldKeys;
import io.github.sonofvader12.consolecrafting.tabs.RecipeSearch;
import io.github.sonofvader12.consolecrafting.tabs.ResolvedTabs;
import io.github.sonofvader12.consolecrafting.tabs.SaveResult;
import io.github.sonofvader12.consolecrafting.tabs.TabFolder;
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
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import org.lwjgl.glfw.GLFW;

/**
 * Tabs on top, a row of recipes whose variants scroll up and down, and below that the ingredients and inventory.
 * Search results from every tab can take the place of the row, and then the tab of the selected one is raised.
 * Only asks the server to craft; what it shows as craftable is a prediction.
 *
 * <p>Also opens without a crafting table, for the recipes that fit the inventory's smaller grid.
 */
public class ConsoleCraftingScreen extends Screen implements MenuAccess<AbstractContainerMenu> {
	private static final ResourceLocation CRAFTING_TABLE = ResourceLocation.withDefaultNamespace("textures/gui/container/crafting_table.png");
	private static final int WIDTH = TabPanel.WIDTH;
	private static final int HEIGHT = TabPanel.HEIGHT;
	private static final int BOTTOM_BUTTON_WIDTH = 110;

	private static final int SLOT_SIZE = TabPanel.SLOT_SIZE;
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

	// On the line of the recipe's name, which is shortened to leave room for these.
	private static final int NAME_Y = GRID_Y - 11;
	private static final String FAVORITE = "\u2605";
	private static final String NOT_FAVORITE = "\u2606";
	private static final int STAR_GAP = 3;
	private static final int STAR_WIDTH = 9;
	private static final int STAR_HINT_WIDTH = 16;

	/** Keys that could craft, close or change a favorite if they are still held from before this screen came up. */
	private static final int[] KEYS_TO_RELEASE = {InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER,
			InputConstants.KEY_SPACE, InputConstants.KEY_ESCAPE, InputConstants.KEY_F};

	private static final int TEXT_COLOR = TabPanel.TEXT_COLOR;
	private static final int FAVORITE_COLOR = 0xFFB06000;
	private static final int MISSING_BEHIND = 0x80FF0000;
	private static final int MISSING_IN_FRONT = 0x60FF8080;
	private static final int INGREDIENT_CYCLE_MILLIS = 1000;

	private static final int MESSAGE_MILLIS = 4000;
	private static final int MESSAGE_MAX_LINES = 3;
	private static final int MESSAGE_BOTTOM = 18;
	private static final int MESSAGE_COLOR = 0xFFFF9090;
	private static final int MESSAGE_BACKGROUND = 0xFF200000;

	/** By grid size, because without a table some tabs are missing. */
	private static final Map<Integer, String> LAST_TABS = new HashMap<>();

	private final AbstractContainerMenu menu;
	private final int gridSize;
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
	private TabPanel panel;
	private int left;
	private int top;
	private boolean favoriteHintReserved;
	/** What came of a change to the favorites. Only set while the narrator collects what to say. */
	private Component announcement;

	/** What the server was last asked for, which may no longer be selected when its answer arrives. */
	private ResolvedTabs.Variant requested;
	private Component message = Component.empty();
	private long messageUntil;

	private ItemStack hovered = ItemStack.EMPTY;
	/** Extra tooltip lines about the hovered ingredient. */
	private List<Component> hoveredProblem = List.of();

	/** @param menu an open crafting table's, or the player's own inventory to craft without one */
	ConsoleCraftingScreen(AbstractContainerMenu menu, Component title) {
		super(title);
		this.menu = menu;
		gridSize = menu instanceof CraftingMenu ? CraftPlanner.TABLE_GRID : CraftPlanner.INVENTORY_GRID;
	}

	@Override
	public AbstractContainerMenu getMenu() {
		return menu;
	}

	boolean isAtTable() {
		return gridSize == CraftPlanner.TABLE_GRID;
	}

	@Override
	protected void init() {
		panel = new TabPanel(font, width, height);
		left = panel.left;
		top = panel.top;
		craftButton = addRenderableWidget(Button.builder(Component.empty(), button -> requestCraft())
				.bounds(left + GRID_X, top + 149, 114, 18).build());
		regularGridButton = addRenderableWidget(Button.builder(Component.translatable("consolecrafting.screen." + (isAtTable() ? "regular_grid" : "inventory")),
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
		if (CraftingKey.isHeld()) {
			heldKeys.press(CraftingKey.code());
		}
		heldKeys.spend();
	}

	/** Without a table, the inventory. */
	void openRegularGrid() {
		onceOnTop(() -> CraftingScreenSwap.openVanilla(this));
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

	/** Beside the star. Empty if nothing is selected. Needs {@link #reserveFavoriteHint}. */
	Optional<ScreenRectangle> favoriteHintArea() {
		// A little higher, because the icons are taller than text and the grid begins right below.
		return starArea().map(star -> new ScreenRectangle(star.right() + 1, star.top() - 1, STAR_HINT_WIDTH, star.height()));
	}

	/** Shortens long recipe names a little more. Only while the hint is shown, as few names need it. */
	void reserveFavoriteHint(boolean reserve) {
		favoriteHintReserved = reserve;
	}

	ScreenRectangle closeHintArea() {
		return new ScreenRectangle(left + BOTTOM_BUTTON_WIDTH, top + HEIGHT + 4, WIDTH - 2 * BOTTOM_BUTTON_WIDTH, 20);
	}

	ScreenRectangle previousTabHintArea() {
		return panel.previousTabHintArea();
	}

	ScreenRectangle nextTabHintArea() {
		return panel.nextTabHintArea();
	}

	/** @return false once the table or this screen was closed, or the player died or was replaced */
	boolean isStillOpen() {
		LocalPlayer player = Minecraft.getInstance().player;
		return player.isAlive() && !player.isRemoved() && player.containerMenu == menu && (isAtTable() || CraftingScreenSwap.isTracked(this));
	}

	@Override
	public void tick() {
		if (!minecraft.player.isAlive() || minecraft.player.isRemoved() || !isAtTable() && !isStillOpen()) {
			close();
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
		showMessage(text);
		minecraft.getNarrator().sayNow(text);
	}

	private void showMessage(Component text) {
		message = text;
		messageUntil = Util.getMillis() + MESSAGE_MILLIS;
	}

	/** The refusal or problem on show, if any. */
	Optional<Component> currentMessage() {
		return Util.getMillis() < messageUntil ? Optional.of(message) : Optional.empty();
	}

	/** Follows changes to the inventory and tabs, which the server can make at any time. */
	private void refresh() {
		refresh(false);
	}

	/** @param favoriteChanged if the tabs are new only because of that, and everything else should look the same */
	private void refresh(boolean favoriteChanged) {
		List<ItemStack> inventory = minecraft.player.getInventory().items;
		boolean inventoryChanged = !ItemStack.listMatches(knownInventory, inventory);
		if (inventoryChanged) {
			knownInventory = inventory.stream().map(ItemStack::copy).toList();
			statuses.clear();
		}

		TabSelection earlier = selection;
		Optional<ResourceLocation> earlierRecipe = earlier == null ? Optional.empty() : selectedRecipe();
		ResolvedTabs tabs = isAtTable() ? ClientTabs.current() : ClientTabs.currentWithoutTable();
		boolean tabsChanged = tabs != knownTabs;
		if (tabsChanged) {
			if (tabs.tabs().isEmpty()) {
				if (!isAtTable() && selection != null) {
					// A reload can leave nothing that fits. What is on show stays, but cannot be crafted any more.
					statuses.clear();
					showSelected();
				}
				return;
			}
			knownTabs = tabs;
			statuses.clear();
			selection = new TabSelection(tabs, TabPanel.VISIBLE_TABS, TabPanel.VISIBLE_SLOTS, this::isCraftable);
			selection.selectTab(LAST_TABS.getOrDefault(gridSize, ""));
			if (earlier != null && favoriteChanged) {
				selection.restoreAfterFavorite(earlier);
			} else if (earlier != null) {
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
				if (favoriteChanged) {
					selection.updateResultsAfterFavorite(find(searchedText), earlier);
				} else {
					selection.updateResults(find(searchedText), earlierRecipe);
				}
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
		ingredients = recipe == null ? List.of() : CraftPlanner.preview(recipe, gridSize, knownInventory);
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
		LAST_TABS.put(gridSize, selection.tab().id());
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
			return CraftPlanner.plan(recipe, gridSize, knownInventory, minecraft.level, minecraft.level.registryAccess()).status();
		});
	}

	private void requestCraft() {
		selection.variant().filter(this::isCraftable).ifPresent(variant -> {
			requested = variant;
			if (isAtTable()) {
				CraftRequestSender.requestCraft(variant.recipeId());
			} else {
				CraftRequestSender.requestCraftWithoutTable(variant.recipeId());
			}
		});
	}

	void requestCraftWithSound() {
		if (selection.variant().filter(this::isCraftable).isPresent()) {
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
			requestCraft();
		}
	}

	// --- Favorites ---

	/** Adds the selected recipe's item to the Favorites tab, or takes it out again. Everything else stays as it is. */
	void toggleFavorite() {
		if (selection.variant().isEmpty()) {
			return;
		}
		minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
		FavoriteResult result = ClientTabs.toggleFavorite(selection.variant().get().itemId(),
				Component.translatable("consolecrafting.favorites").getString());
		switch (result) {
			case FavoriteResult.Added added -> favoriteChanged("consolecrafting.favorites.added");
			case FavoriteResult.Removed removed -> favoriteChanged("consolecrafting.favorites.removed");
			case FavoriteResult.Refused refused -> favoriteFailed(Component.translatable(refused.reason() == EditResult.TAB_FULL
					? "consolecrafting.favorites.full" : "consolecrafting.favorites.failed"));
			case FavoriteResult.NotSaved notSaved -> favoriteFailed(describe(notSaved.problem()));
		}
	}

	private void favoriteFailed(Component problem) {
		showMessage(problem);
		announce(problem);
	}

	private void favoriteChanged(String result) {
		refresh(true);
		// The tab is another one if that was the last favorite.
		LAST_TABS.put(gridSize, selection.tab().id());
		announce(Component.translatable(result));
	}

	/** Together with whatever else there is to say, which would otherwise interrupt it a moment later. */
	private void announce(Component text) {
		announcement = text;
		triggerImmediateNarration(true);
		announcement = null;
	}

	private static Component describe(SaveResult problem) {
		if (problem instanceof SaveResult.Conflict conflict) {
			return Component.translatable("consolecrafting.favorites.conflict", conflict.fileName());
		}
		if (problem instanceof SaveResult.Failed failed && TabFolder.read(TabFolder.configFolder()).skipped().stream()
				.anyMatch(file -> file.fileName().equals(failed.fileName()))) {
			return Component.translatable("consolecrafting.favorites.broken_file", failed.fileName());
		}
		return Component.translatable("consolecrafting.favorites.failed");
	}

	// --- Editing tabs ---

	/** Where the selected recipe lives, which for a search result is not the tab from before the search. */
	String selectedTab() {
		return selection.litTab() == TabSelection.NO_TAB ? selection.tab().id() : selection.tabs().get(selection.litTab()).id();
	}

	/** Empty if nothing is selected. */
	Optional<ResourceLocation> selectedItem() {
		return selection.variant().map(ResolvedTabs.Variant::itemId);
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
		} else if (CraftingKey.KEY.matches(key, scanCode)) {
			// Before the others, so that the key that opens this screen closes it whatever it is.
			close();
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
		} else if (key == InputConstants.KEY_F && !hasModifier(modifiers)) {
			toggleFavorite();
			// Otherwise a held F would add and remove it in turns.
			heldKeys.spend(key);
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

	private static boolean hasModifier(int modifiers) {
		return (modifiers & (GLFW.GLFW_MOD_SUPER | GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SHIFT)) != 0;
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
		// Without the left button nothing here could be clicked.
		if (button != InputConstants.MOUSE_BUTTON_LEFT && CraftingKey.KEY.matchesMouse(button)) {
			close();
			return true;
		}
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
		if (isOverStar(mouseX, mouseY)) {
			toggleFavorite();
			return true;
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
		int line = panel.lineAt(mouseY);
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

	private int tabAt(double mouseX, double mouseY) {
		return panel.tabAt(selection, mouseX, mouseY);
	}

	private int slotAt(double mouseX, double mouseY) {
		return panel.slotAt(selection, mouseX, mouseY);
	}

	private boolean isOverStar(double mouseX, double mouseY) {
		return starArea().filter(star -> mouseX >= star.left() && mouseX < star.right() && mouseY >= star.top() && mouseY < star.bottom()).isPresent();
	}

	/** Right after the selected recipe's name. Empty if nothing is selected. */
	private Optional<ScreenRectangle> starArea() {
		return selection.variant().map(variant -> new ScreenRectangle(
				left + GRID_X + font.width(shownName(variant)) + STAR_GAP - 1, top + NAME_Y - 2, STAR_WIDTH + 1, 11));
	}

	private String shownName(ResolvedTabs.Variant variant) {
		int maxWidth = INVENTORY_X - GRID_X - 6 - STAR_GAP - STAR_WIDTH - (favoriteHintReserved ? STAR_HINT_WIDTH : 0);
		return shorten(variant.result().getHoverName().getString(), maxWidth);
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

	/** Leaves the table, or the inventory's grid. */
	void close() {
		if (isAtTable() || CraftingScreenSwap.isTracked(this) || minecraft.player.hasContainerOpen()) {
			minecraft.player.closeContainer();
		} else {
			// Closed before, and the server was told then.
			minecraft.setScreen(null);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	protected void updateNarrationState(NarrationElementOutput output) {
		MutableComponent shown = Component.empty().append(rowName()).append(", ");
		selection.variant().ifPresentOrElse(variant -> {
			shown.append(variant.result().getCount() + " ").append(variant.result().getHoverName()).append(", ");
			if (ClientTabs.isFavorite(variant.itemId())) {
				shown.append(Component.translatable("consolecrafting.favorites.selected")).append(", ");
			}
			shown.append(craftButton.getMessage());
		}, () -> shown.append(Component.translatable("consolecrafting.screen.search.no_matches")));
		if (isTyping()) {
			searchBox.updateNarration(output);
		}
		// The order of the types is the order they are read in. Apart, so that a later update does not repeat the rest.
		if (announcement != null) {
			output.add(NarratedElementType.POSITION, announcement);
		}
		output.add(NarratedElementType.HINT, shown);
	}

	// --- Drawing ---

	@Override
	public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		renderTransparentBackground(graphics);
		panel.draw(graphics, selection);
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
		} else if (isOverStar(mouseX, mouseY)) {
			graphics.renderTooltip(font, Component.translatable(isSelectedFavorite()
					? "consolecrafting.favorites.remove" : "consolecrafting.favorites.add"), mouseX, mouseY);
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

	private void drawHeader(GuiGraphics graphics) {
		int nameEnd = SEARCH_HINT_X - 4;
		if (selection.variantCount() > 1) {
			String position = (selection.variantIndex() + 1) + "/" + selection.variantCount();
			nameEnd -= font.width(position);
			graphics.drawString(font, position, left + nameEnd, top + 7, TEXT_COLOR, false);
			nameEnd -= 6;
		}
		graphics.drawString(font, shorten(rowName().getString(), nameEnd - 8), left + 8, top + 7, TEXT_COLOR, false);
		panel.drawTabArrows(graphics, selection);
	}

	private Component rowName() {
		if (selection.litTab() == TabSelection.NO_TAB) {
			return Component.translatable("consolecrafting.screen.search.results");
		}
		String tab = selection.tabs().get(selection.litTab()).name();
		return selection.isSearching() ? Component.translatable("consolecrafting.screen.search.results_in", tab) : Component.literal(tab);
	}

	private void drawRow(GuiGraphics graphics, int mouseX, int mouseY) {
		int y = top + TabPanel.ROW_Y;
		if (selection.slots().isEmpty()) {
			String text = shorten(Component.translatable("consolecrafting.screen.search.no_matches").getString(), TabPanel.VISIBLE_SLOTS * SLOT_SIZE);
			graphics.drawString(font, text, left + (WIDTH - font.width(text)) / 2, y + 5, TEXT_COLOR, false);
			return;
		}
		int last = Math.min(selection.firstSlot() + TabPanel.VISIBLE_SLOTS, selection.slots().size());
		for (int slot = selection.firstSlot(); slot < last; slot++) {
			drawVariant(graphics, selection.variantOf(slot), slotX(slot), y, mouseX, mouseY);
		}
		panel.drawRowArrows(graphics, selection.firstSlot(), selection.slots().size());

		int selectedX = slotX(selection.slotIndex());
		if (selection.variantCount() > 1) {
			drawVariant(graphics, selection.neighbour(-1), selectedX, y - SLOT_SIZE, mouseX, mouseY);
			drawVariant(graphics, selection.neighbour(1), selectedX, y + SLOT_SIZE, mouseX, mouseY);
		}
		panel.drawSelection(graphics, selectedX);
	}

	private int slotX(int slot) {
		return panel.slotX(slot - selection.firstSlot());
	}

	private void drawVariant(GuiGraphics graphics, ResolvedTabs.Variant variant, int x, int y, int mouseX, int mouseY) {
		drawStack(graphics, variant.result(), x, y, mouseX, mouseY);
		if (!isCraftable(variant)) {
			graphics.fill(RenderType.guiGhostRecipeOverlay(), x + 1, y + 1, x + 17, y + 17, TabPanel.GREYED_OUT);
		}
	}

	private void drawIngredients(GuiGraphics graphics, int mouseX, int mouseY) {
		ItemStack result = selection.variant().map(ResolvedTabs.Variant::result).orElse(ItemStack.EMPTY);
		selection.variant().ifPresent(variant -> graphics.drawString(font, shownName(variant), left + GRID_X, top + NAME_Y, TEXT_COLOR, false));
		starArea().ifPresent(star -> graphics.drawString(font, isSelectedFavorite() ? FAVORITE : NOT_FAVORITE, star.left() + 1, top + NAME_Y,
				isSelectedFavorite() ? FAVORITE_COLOR : TEXT_COLOR, false));

		// A smaller grid goes in the middle of the room for the larger one, and the rest moves as much closer.
		int inset = (CraftPlanner.TABLE_GRID - gridSize) * SLOT_SIZE / 2;
		int gridX = left + GRID_X + inset;
		int gridY = top + GRID_Y + inset;
		for (int position = 0; position < gridSize * gridSize; position++) {
			graphics.blitSprite(TabPanel.SLOT, gridX + position % gridSize * SLOT_SIZE, gridY + position / gridSize * SLOT_SIZE, SLOT_SIZE, SLOT_SIZE);
		}
		for (CraftPlanner.Cell cell : ingredients) {
			int x = gridX + cell.position() % gridSize * SLOT_SIZE;
			int y = gridY + cell.position() / gridSize * SLOT_SIZE;
			boolean missing = cell.supplied().isEmpty();
			ItemStack shown = !missing ? cell.supplied() : cell.kept().isEmpty() ? exampleOf(cell) : cell.kept();
			if (missing) {
				graphics.fill(x + 1, y + 1, x + 17, y + 17, MISSING_BEHIND);
			}
			graphics.renderItem(shown, x + 1, y + 1);
			if (missing) {
				graphics.fill(RenderType.guiGhostRecipeOverlay(), x + 1, y + 1, x + 17, y + 17, MISSING_IN_FRONT);
			}
			if (TabPanel.isOver(x, y, mouseX, mouseY)) {
				hovered = shown;
				hoveredProblem = problemWith(cell);
			}
		}

		graphics.blit(CRAFTING_TABLE, left + GRID_X + 59 - inset, top + GRID_Y + 20, 90, 35, 22, 15);
		int resultX = left + GRID_X + 86 - inset;
		int resultY = top + GRID_Y + 14;
		graphics.blit(CRAFTING_TABLE, resultX, resultY, 119, 30, 26, 26);
		graphics.renderItem(result, resultX + 5, resultY + 5);
		graphics.renderItemDecorations(font, result, resultX + 5, resultY + 5);
		if (TabPanel.isOver(resultX + 4, resultY + 4, mouseX, mouseY)) {
			hovered = result;
		}
	}

	private boolean isSelectedFavorite() {
		return selection.variant().filter(variant -> ClientTabs.isFavorite(variant.itemId())).isPresent();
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
		return panel.shorten(text, maxWidth);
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
		graphics.blitSprite(TabPanel.SLOT, x, y, SLOT_SIZE, SLOT_SIZE);
		graphics.renderItem(stack, x + 1, y + 1);
		graphics.renderItemDecorations(font, stack, x + 1, y + 1);
		if (TabPanel.isOver(x, y, mouseX, mouseY)) {
			hovered = stack;
		}
	}
}
