package io.github.sonofvader12.consolecrafting.tabs;

/** What came of toggling a favorite. */
public sealed interface FavoriteResult {
	record Added() implements FavoriteResult {
	}

	record Removed() implements FavoriteResult {
	}

	/** Nothing changed, for example because Favorites is full. */
	record Refused(EditResult reason) implements FavoriteResult {
	}

	/** Nothing changed, because the file could not be written. Never {@link SaveResult.Saved}. */
	record NotSaved(SaveResult problem) implements FavoriteResult {
	}
}
