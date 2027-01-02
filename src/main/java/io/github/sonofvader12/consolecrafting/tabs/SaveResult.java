package io.github.sonofvader12.consolecrafting.tabs;

import java.util.List;

/** What came of saving changed tabs. Tabs are given by ID and files by name. */
public sealed interface SaveResult {
	/**
	 * Everything is saved.
	 *
	 * @param takenOver files that were skipped as duplicates and are now in use, because the file before them was
	 *        removed. Such a tab does not look like the server's version after a reset.
	 */
	record Saved(List<String> tabs, List<String> takenOver) implements SaveResult {
	}

	/** Nothing was written, because the file is not as it was when the draft was made. Start a new draft to go on. */
	record Conflict(String fileName, Cause cause) implements SaveResult {
	}

	/** Saving stopped here. Tabs saved before that stay saved, and saving again tries the rest. */
	record Failed(List<String> saved, String fileName, String problem) implements SaveResult {
	}

	enum Cause {
		CHANGED,
		GONE,
		/** A new file has the name that a tab needs, or the same tab ID. */
		TAKEN
	}
}
