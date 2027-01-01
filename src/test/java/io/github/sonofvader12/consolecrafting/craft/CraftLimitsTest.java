package io.github.sonofvader12.consolecrafting.craft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CraftLimitsTest {
	private static final long SECOND = 1_000_000_000L;
	private static final long MILLI = 1_000_000L;
	/** Close to overflowing, because System.nanoTime may start anywhere. */
	private static final long START = Long.MAX_VALUE - SECOND;
	private static final UUID PLAYER = new UUID(0, 1);
	private static final UUID OTHER = new UUID(0, 2);

	private final CraftLimits limits = new CraftLimits();

	@Test
	void bucketAllowsTheBurstThenRefillsAtTheSteadyRate() {
		TokenBucket bucket = new TokenBucket(10, 5, START);
		assertEquals(5, taken(bucket, START, 20));
		assertFalse(bucket.tryTake(START + 99 * MILLI));
		assertTrue(bucket.tryTake(START + 101 * MILLI));
		assertFalse(bucket.tryTake(START + 101 * MILLI));
		assertEquals(3, taken(bucket, START + 402 * MILLI, 20));
	}

	@Test
	void bucketNeverHoldsMoreThanTheBurst() {
		TokenBucket bucket = new TokenBucket(10, 5, START);
		assertEquals(5, taken(bucket, START + 3600 * SECOND, 20));
	}

	@Test
	void bucketIgnoresTimeGoingBackwards() {
		TokenBucket bucket = new TokenBucket(10, 5, START);
		assertEquals(5, taken(bucket, START, 20));
		assertFalse(bucket.tryTake(START - 10 * SECOND));
		assertFalse(bucket.tryTake(START));
	}

	@Test
	void holdingEnterForAMinuteIsNeverRejected() {
		for (int i = 0; i < 30 * 60; i++) {
			assertTrue(limits.allowRequest(PLAYER, START + i * SECOND / 30), "request " + i);
		}
	}

	@Test
	void fastUnevenClickingIsNeverRejected() {
		Random random = new Random(20);
		for (int i = 0; i < 20 * 60; i++) {
			long jitter = random.nextLong(50 * MILLI);
			assertTrue(limits.allowRequest(PLAYER, START + i * SECOND / 20 + jitter), "click " + i);
		}
	}

	/** Enter stays held while the server freezes again and again, so each freeze delivers its requests at one instant. */
	@Test
	void holdingEnterThroughLagSpikesIsNeverRejected() {
		long freeze = 5 * SECOND;
		for (int i = 0; i < 30 * 60; i++) {
			long sent = i * SECOND / 30;
			long handled = (sent / freeze + 1) * freeze;
			assertTrue(limits.allowRequest(PLAYER, START + handled), "request " + i);
		}
	}

	@Test
	void floodIsHeldToTheSteadyRate() {
		int allowed = 0;
		for (int i = 0; i < 100_000; i++) {
			if (limits.allowRequest(PLAYER, START + i * 10 * SECOND / 100_000)) {
				allowed++;
			}
		}
		assertEquals(CraftLimits.REQUEST_BURST + 10 * CraftLimits.REQUESTS_PER_SECOND, allowed, 1);
	}

	@Test
	void refusalReportsAreFarRarer() {
		int reported = 0;
		for (int i = 0; i < 100_000; i++) {
			if (limits.allowReport(PLAYER, START + i * 10 * SECOND / 100_000)) {
				reported++;
			}
		}
		assertEquals(CraftLimits.REPORT_BURST + 10 * CraftLimits.REPORTS_PER_SECOND, reported, 1);
		assertTrue(limits.allowRequest(PLAYER, START + 10 * SECOND), "reports must not use up requests");
	}

	@Test
	void playersDoNotShareALimit() {
		while (limits.allowRequest(PLAYER, START)) {
		}
		assertTrue(limits.allowRequest(OTHER, START));
	}

	@Test
	void forgottenPlayersTakeNoMemory() {
		limits.allowRequest(PLAYER, START);
		limits.allowReport(PLAYER, START);
		limits.allowRequest(OTHER, START);
		assertEquals(2, limits.trackedPlayers());
		limits.forget(PLAYER);
		assertEquals(1, limits.trackedPlayers());
		limits.forgetAll();
		assertEquals(0, limits.trackedPlayers());
	}

	private static int taken(TokenBucket bucket, long now, int attempts) {
		int taken = 0;
		for (int i = 0; i < attempts; i++) {
			taken += bucket.tryTake(now) ? 1 : 0;
		}
		return taken;
	}
}
