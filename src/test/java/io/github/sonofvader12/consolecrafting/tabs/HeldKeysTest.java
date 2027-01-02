package io.github.sonofvader12.consolecrafting.tabs;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class HeldKeysTest {
	private static final int ENTER = 1;
	private static final int SLASH = 2;

	private final HeldKeys keys = new HeldKeys();

	@Test
	void repeatsCountUntilSpentAndAgainAfterARelease() {
		assertTrue(keys.press(ENTER));
		assertTrue(keys.press(ENTER));
		assertTrue(keys.counts(ENTER));
		keys.spend();
		assertFalse(keys.press(ENTER));
		assertFalse(keys.press(ENTER));
		assertFalse(keys.counts(ENTER));
		keys.release(ENTER);
		assertFalse(keys.counts(ENTER));
		assertTrue(keys.press(ENTER));
	}

	@Test
	void onlyKeysHeldAtThatMomentAreSpent() {
		keys.press(SLASH);
		keys.spend();
		assertTrue(keys.isLatestSpent());
		assertTrue(keys.press(ENTER));
		assertFalse(keys.isLatestSpent());
		assertFalse(keys.press(SLASH));
		assertTrue(keys.isLatestSpent());
		keys.release(SLASH);
		assertFalse(keys.isLatestSpent());
	}

	@Test
	void oneKeyCanBeSpentWhileAnotherGoesOn() {
		keys.press(ENTER);
		keys.press(SLASH);
		keys.spend(SLASH);
		assertFalse(keys.press(SLASH));
		assertTrue(keys.press(ENTER));
		keys.release(SLASH);
		assertTrue(keys.press(SLASH));

		keys.release(SLASH);
		keys.spend(SLASH);
		assertTrue(keys.press(SLASH), "a key that is not held cannot be spent");
	}

	@Test
	void clearForgetsEverything() {
		keys.press(ENTER);
		keys.spend();
		keys.clear();
		assertFalse(keys.counts(ENTER));
		assertTrue(keys.press(ENTER));
	}
}
