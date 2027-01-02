package io.github.sonofvader12.consolecrafting.tabs;

/** What came of one edit in a {@link TabDraft}. Everything except {@link #DONE} left the draft as it was. */
public enum EditResult {
	DONE,
	/** It is already like that. */
	UNCHANGED,
	/** The tab already has everything that should be copied to it. */
	ALREADY_THERE,
	TAB_FULL,
	SLOT_FULL,
	/** No order number is free between the two tabs. Other tabs are never renumbered to make one. */
	NO_ROOM_BETWEEN_TABS,
	NAME_BLANK,
	NAME_TOO_LONG,
	ITEM_ID_TOO_LONG,
	/** Automatic tabs hold what no other tab lists, so nothing can be put there and nothing about them can change. */
	AUTOMATIC_TAB,
	/** The tab, slot or item does not exist, for example because a reload removed its recipe. */
	NOT_THERE
}
