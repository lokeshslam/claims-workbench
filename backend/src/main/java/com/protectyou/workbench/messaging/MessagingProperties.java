package com.protectyou.workbench.messaging;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** workbench.messaging.* in application.properties. */
@ConfigurationProperties("workbench.messaging")
record MessagingProperties(boolean senderEnabled, Duration gatewayTimeout, FakeGateway fakeGateway) {

	/** FakeRepairerGateway: a random delay in [minDelay, maxDelay], and one repairer whose system is always down. */
	record FakeGateway(long failingRepairerId, Duration minDelay, Duration maxDelay) {
	}
}
