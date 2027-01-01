package io.github.sonofvader12.consolecrafting.craft;

/** Allows a short burst, then a steady rate. The caller supplies the time, in nanoseconds of any steady clock. */
final class TokenBucket {
	private static final double NANOS_PER_SECOND = 1_000_000_000;

	private final double perSecond;
	private final int burst;
	private double tokens;
	private long updatedAt;

	TokenBucket(double perSecond, int burst, long now) {
		this.perSecond = perSecond;
		this.burst = burst;
		this.tokens = burst;
		this.updatedAt = now;
	}

	boolean tryTake(long now) {
		// Subtracting first is what System.nanoTime needs, since its values may wrap around.
		long elapsed = Math.max(0, now - updatedAt);
		updatedAt += elapsed;
		tokens = Math.min(burst, tokens + elapsed * perSecond / NANOS_PER_SECOND);
		if (tokens < 1) {
			return false;
		}
		tokens--;
		return true;
	}
}
