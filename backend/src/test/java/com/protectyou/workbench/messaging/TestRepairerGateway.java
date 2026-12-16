package com.protectyou.workbench.messaging;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Replaces FakeRepairerGateway in integration tests (found by component scanning, like TestData). It answers at
 * once unless told otherwise, and fails only for repairers a test names. Tests call reset() first.
 */
@Component
@Primary
class TestRepairerGateway implements RepairerGateway {

	private final Set<Long> failing = ConcurrentHashMap.newKeySet();
	private final List<RepairerDelivery> sent = new CopyOnWriteArrayList<>();
	private volatile Duration delay = Duration.ZERO;

	void reset() {
		failing.clear();
		sent.clear();
		delay = Duration.ZERO;
	}

	void failFor(long repairerId) {
		failing.add(repairerId);
	}

	void answerAfter(Duration delay) {
		this.delay = delay;
	}

	List<RepairerDelivery> sent() {
		return List.copyOf(sent);
	}

	@Override
	public void send(RepairerDelivery delivery) {
		try {
			Thread.sleep(delay);
		}
		catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new RepairerUnavailableException("Delivery was interrupted");
		}
		if (failing.contains(delivery.repairerId())) {
			throw new RepairerUnavailableException("Repairer system unavailable");
		}
		sent.add(delivery);
	}
}
