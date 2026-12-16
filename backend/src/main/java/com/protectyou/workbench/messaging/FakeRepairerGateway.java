package com.protectyou.workbench.messaging;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Component;

/**
 * Stands in for the repairers' systems (ADR 0007): answers after a random 0.5–1.5 s, and always fails for one
 * configured repairer, so failure and Retry can be shown live.
 */
@Component
class FakeRepairerGateway implements RepairerGateway {

	private final MessagingProperties.FakeGateway settings;

	FakeRepairerGateway(MessagingProperties properties) {
		this.settings = properties.fakeGateway();
	}

	@Override
	public void send(RepairerDelivery delivery) {
		long delayMillis = ThreadLocalRandom.current()
				.nextLong(settings.minDelay().toMillis(), settings.maxDelay().toMillis() + 1);
		try {
			Thread.sleep(delayMillis);
		}
		catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new RepairerUnavailableException("Delivery was interrupted");
		}
		if (delivery.repairerId() == settings.failingRepairerId()) {
			throw new RepairerUnavailableException("Repairer system unavailable");
		}
	}
}
