package io.github.sonofvader12.consolecrafting.craft;

public enum CraftStatus {
	CRAFTED,
	PLAYER_CANNOT_CRAFT,
	NO_CRAFTING_TABLE,
	UNKNOWN_RECIPE,
	UNSUPPORTED_RECIPE,
	RECIPE_LOCKED,
	MISSING_INGREDIENTS,
	/** The recipe refused the ingredients chosen for it, which only unusual mod recipes should do. */
	RECIPE_MISMATCH,
	DISABLED_ITEM,
	NO_ROOM
}
