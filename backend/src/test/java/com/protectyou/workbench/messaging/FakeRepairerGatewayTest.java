package com.protectyou.workbench.messaging;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FakeRepairerGatewayTest {

	private final FakeRepairerGateway gateway = new FakeRepairerGateway(new MessagingProperties(true,
			Duration.ofSeconds(3), new MessagingProperties.FakeGateway(4, Duration.ZERO, Duration.ZERO)));

	@Test
	void alwaysFailsForTheConfiguredRepairer() {
		assertThatThrownBy(() -> gateway.send(new RepairerDelivery(1, 4, "MC-2026-0014", "Hello")))
				.isInstanceOf(RepairerUnavailableException.class)
				.hasMessage("Repairer system unavailable");
	}

	@Test
	void deliversToEveryOtherRepairer() {
		assertThatCode(() -> gateway.send(new RepairerDelivery(1, 1, "MC-2026-0012", "Hello")))
				.doesNotThrowAnyException();
	}
}
