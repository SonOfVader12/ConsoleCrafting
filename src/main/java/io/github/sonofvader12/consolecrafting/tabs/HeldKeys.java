package io.github.sonofvader12.consolecrafting.tabs;

import java.util.HashSet;
import java.util.Set;

/**
 * A held key keeps reporting presses. This tells which of them still count after the meaning of the key has changed,
 * so that the Enter that leaves the search box does not go on to craft.
 */
public final class HeldKeys {
	private final Set<Integer> held = new HashSet<>();
	private final Set<Integer> spent = new HashSet<>();
	private int latest;

	/** Call for every press, repeated ones too. @return false if the key has to be released first */
	public boolean press(int key) {
		latest = key;
		held.add(key);
		return !spent.contains(key);
	}

	public void release(int key) {
		held.remove(key);
		spent.remove(key);
	}

	/** Makes everything held now do nothing more until it is released. */
	public void spend() {
		spent.addAll(held);
	}

	/** The same for one held key, whose action must not repeat. */
	public void spend(int key) {
		if (held.contains(key)) {
			spent.add(key);
		}
	}

	public void clear() {
		held.clear();
		spent.clear();
	}

	/** Whether the key is held and still counts. */
	public boolean counts(int key) {
		return held.contains(key) && !spent.contains(key);
	}

	/** Whether a character that arrives now comes from a key that no longer counts. */
	public boolean isLatestSpent() {
		return spent.contains(latest);
	}
}
