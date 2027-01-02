package io.github.sonofvader12.consolecrafting.client;

import io.github.sonofvader12.consolecrafting.tabs.TabSelection;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.resources.ResourceLocation;

/** The panel, its tabs and its row of slots, which the crafting screen and the tab editor have in common. */
final class TabPanel {
	private static final ResourceLocation PANEL = ResourceLocation.withDefaultNamespace("textures/gui/demo_background.png");
	private static final int PANEL_TEXTURE_WIDTH = 248;
	private static final int PANEL_TEXTURE_HEIGHT = 166;
	static final ResourceLocation SLOT = ResourceLocation.withDefaultNamespace("container/slot");
	private static final ResourceLocation SELECTION = ResourceLocation.withDefaultNamespace("hud/hotbar_selection");
	private static final String TAB_SPRITE = "container/creative_inventory/tab_top_";

	// Fits Minecraft's smallest scaled window, 320x240, including the tabs above and the button below.
	static final int WIDTH = 300;
	static final int HEIGHT = 176;
	static final int TABS_ABOVE = 28;
	private static final int BUTTON_BELOW = 24;

	private static final int TAB_SPACING = 27;
	private static final int TAB_WIDTH = 26;
	private static final int TAB_HEIGHT = 32;
	static final int VISIBLE_TABS = 10;
	/** Centres the tabs, which leaves room on both sides for the arrows and a controller's button icons. */
	private static final int TABS_X = (WIDTH - VISIBLE_TABS * TAB_SPACING) / 2;
	private static final int TAB_HINT_SIZE = 16;
	private static final int TAB_HINT_GAP = 2;
	static final int SLOT_SIZE = 18;
	static final int VISIBLE_SLOTS = 14;
	static final int ROW_X = 24;
	static final int ROW_Y = 37;

	static final int TEXT_COLOR = 0xFF404040;
	static final int GREYED_OUT = 0xB08B8B8B;

	final int left;
	final int top;
	private final Font font;

	/** Centred in the window. */
	TabPanel(Font font, int windowWidth, int windowHeight) {
		this.font = font;
		left = (windowWidth - WIDTH) / 2;
		top = (windowHeight - TABS_ABOVE - HEIGHT - BUTTON_BELOW) / 2 + TABS_ABOVE;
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

	/** @return the tab under the mouse, or -1 */
	int tabAt(TabSelection selection, double mouseX, double mouseY) {
		if (mouseY < top - TABS_ABOVE || mouseY >= top || mouseX < left + TABS_X) {
			return -1;
		}
		int column = (int) (mouseX - left - TABS_X) / TAB_SPACING;
		int tab = selection.firstTab() + column;
		return column < VISIBLE_TABS && tab < selection.tabs().size() ? tab : -1;
	}

	/** @return the slot whose column is under the mouse, on any of the three lines, or -1 */
	int slotAt(TabSelection selection, double mouseX, double mouseY) {
		if (mouseX < left + ROW_X || Math.abs(lineAt(mouseY)) > 1) {
			return -1;
		}
		int column = (int) (mouseX - left - ROW_X) / SLOT_SIZE;
		int slot = selection.firstSlot() + column;
		return column < VISIBLE_SLOTS && slot < selection.slots().size() ? slot : -1;
	}

	/** @return 0 on the recipe row, -1 on the variant above it, 1 on the variant below it */
	int lineAt(double mouseY) {
		return (int) Math.floor((mouseY - top - ROW_Y) / SLOT_SIZE);
	}

	static boolean isOver(int x, int y, int mouseX, int mouseY) {
		return mouseX >= x && mouseX < x + SLOT_SIZE && mouseY >= y && mouseY < y + SLOT_SIZE;
	}

	/** The panel with all its tabs. */
	void draw(GuiGraphics graphics, TabSelection selection) {
		for (int tab = selection.firstTab(); tab < lastVisibleTab(selection); tab++) {
			if (tab != selection.litTab()) {
				drawTab(graphics, selection, tab);
			}
		}
		drawPanel(graphics);
		if (selection.litTab() != TabSelection.NO_TAB) {
			// After the panel, so the selected tab covers its edge.
			drawTab(graphics, selection, selection.litTab());
		}
	}

	static int lastVisibleTab(TabSelection selection) {
		return Math.min(selection.firstTab() + VISIBLE_TABS, selection.tabs().size());
	}

	/** Where a tab's icon is. */
	int tabIconX(TabSelection selection, int tab) {
		return left + TABS_X + (tab - selection.firstTab()) * TAB_SPACING + 5;
	}

	int tabIconY() {
		return top - TABS_ABOVE + 9;
	}

	private void drawTab(GuiGraphics graphics, TabSelection selection, int tab) {
		int x = tabIconX(selection, tab);
		// Sprite 1 would only fit a tab at the panel's left edge.
		String state = tab == selection.litTab() ? "selected_2" : "unselected_2";
		graphics.blitSprite(ResourceLocation.withDefaultNamespace(TAB_SPRITE + state), x - 5, top - TABS_ABOVE, TAB_WIDTH, TAB_HEIGHT);
		graphics.renderItem(selection.tabs().get(tab).icon(), x, tabIconY());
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

	/** Shows on which sides there are more tabs. */
	void drawTabArrows(GuiGraphics graphics, TabSelection selection) {
		if (selection.firstTab() > 0) {
			drawTabArrow(graphics, "<", previousTabHintArea());
		}
		if (lastVisibleTab(selection) < selection.tabs().size()) {
			drawTabArrow(graphics, ">", nextTabHintArea());
		}
	}

	private void drawTabArrow(GuiGraphics graphics, String arrow, ScreenRectangle hintArea) {
		graphics.drawCenteredString(font, arrow, hintArea.left() + TAB_HINT_SIZE / 2, hintArea.top() - 8, 0xFFFFFFFF);
	}

	/** Shows on which sides of the row there are more slots. */
	void drawRowArrows(GuiGraphics graphics, int firstSlot, int slots) {
		if (firstSlot > 0) {
			graphics.drawString(font, "<", left + ROW_X - 9, top + ROW_Y + 5, TEXT_COLOR, false);
		}
		if (firstSlot + VISIBLE_SLOTS < slots) {
			graphics.drawString(font, ">", left + ROW_X + VISIBLE_SLOTS * SLOT_SIZE + 4, top + ROW_Y + 5, TEXT_COLOR, false);
		}
	}

	/** The frame around a slot of the row. */
	void drawSelection(GuiGraphics graphics, int slotX) {
		graphics.pose().pushPose();
		// Above the neighbouring items.
		graphics.pose().translate(0, 0, 250);
		graphics.blitSprite(SELECTION, slotX - 3, top + ROW_Y - 3, 24, 23);
		graphics.pose().popPose();
	}

	/** @param column counted from the first slot on show */
	int slotX(int column) {
		return left + ROW_X + column * SLOT_SIZE;
	}

	String shorten(String text, int maxWidth) {
		return font.width(text) <= maxWidth ? text : font.plainSubstrByWidth(text, maxWidth - font.width("...")) + "...";
	}
}
