package com.protectyou.workbench.messaging;

import java.time.Duration;
import java.util.Optional;

/** How long to wait before the next delivery attempt (design.md section 6): 2, 4, 8, 16 s, then give up. */
final class RetrySchedule {

	static final int MAX_ATTEMPTS = 5;

	private RetrySchedule() {
	}

	/** The wait after this many failed attempts, or empty once the message should be marked Failed. */
	static Optional<Duration> waitAfter(int failedAttempts) {
		if (failedAttempts >= MAX_ATTEMPTS) {
			return Optional.empty();
		}
		return Optional.of(Duration.ofSeconds(1L << failedAttempts));
	}
}
