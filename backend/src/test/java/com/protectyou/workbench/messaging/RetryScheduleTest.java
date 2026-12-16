package com.protectyou.workbench.messaging;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RetryScheduleTest {

	@Test
	void waitsTwiceAsLongAfterEachFailure() {
		assertThat(RetrySchedule.waitAfter(1)).contains(Duration.ofSeconds(2));
		assertThat(RetrySchedule.waitAfter(2)).contains(Duration.ofSeconds(4));
		assertThat(RetrySchedule.waitAfter(3)).contains(Duration.ofSeconds(8));
		assertThat(RetrySchedule.waitAfter(4)).contains(Duration.ofSeconds(16));
	}

	@Test
	void stopsAfterTheFifthFailure() {
		assertThat(RetrySchedule.waitAfter(5)).isEmpty();
	}
}
