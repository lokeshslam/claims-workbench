package com.protectyou.workbench.messaging;

import java.time.Clock;
import java.util.concurrent.TimeUnit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Runs the background sender every 2 s (design.md section 6). Off in tests, which call MessageDelivery directly. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "workbench.messaging.sender-enabled", havingValue = "true")
class MessageSendingSchedule {

	private final MessageDelivery delivery;
	private final Clock clock;

	MessageSendingSchedule(MessageDelivery delivery, Clock clock) {
		this.delivery = delivery;
		this.clock = clock;
	}

	/** Two seconds after the previous run ends, so runs never overlap within one instance. */
	@Scheduled(fixedDelay = 2, timeUnit = TimeUnit.SECONDS)
	void sendDueMessages() {
		delivery.deliverDue(clock.instant());
	}
}
