package io.github.sonofvader12.consolecrafting.craft;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Limits how often each player may ask for a craft, and how often they are told about a refusal.
 *
 * <p>Times are real time, not server ticks. Requests that pile up while the server is frozen were still sent at a
 * normal pace, and no ticks pass in which a tick-based limit could make room for them.
 */
public final class CraftLimits {
	/** Holding Enter crafts on every key repeat, which is about 30 a second at Windows' fastest setting. */
	static final double REQUESTS_PER_SECOND = 40;
	/** What holding Enter sends in over six seconds, for requests that arrive together after a lag spike. */
	static final int REQUEST_BURST = 200;
	static final double REPORTS_PER_SECOND = 1;
	static final int REPORT_BURST = 3;

	private record Buckets(TokenBucket requests, TokenBucket reports) {
	}

	private final Map<UUID, Buckets> players = new HashMap<>();

	public boolean allowRequest(UUID player, long nanoTime) {
		return bucketsOf(player, nanoTime).requests().tryTake(nanoTime);
	}

	/** Whether a refusal may be logged and sent to the player. Without this, a flood of requests causes one of replies. */
	public boolean allowReport(UUID player, long nanoTime) {
		return bucketsOf(player, nanoTime).reports().tryTake(nanoTime);
	}

	public void forget(UUID player) {
		players.remove(player);
	}

	public void forgetAll() {
		players.clear();
	}

	int trackedPlayers() {
		return players.size();
	}

	private Buckets bucketsOf(UUID player, long nanoTime) {
		return players.computeIfAbsent(player, id -> new Buckets(
				new TokenBucket(REQUESTS_PER_SECOND, REQUEST_BURST, nanoTime),
				new TokenBucket(REPORTS_PER_SECOND, REPORT_BURST, nanoTime)));
	}
}
