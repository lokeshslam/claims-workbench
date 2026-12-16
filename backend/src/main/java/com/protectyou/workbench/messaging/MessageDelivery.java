package com.protectyou.workbench.messaging;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.protectyou.workbench.claims.ClaimDirectory;

/**
 * The background sender's work (design.md section 6). Each due message is attempted in its own transaction, which
 * holds that row's lock only while its delivery runs: a second app instance skips the row instead of sending it
 * twice. A delivery that timed out may still have arrived, so delivery is at least once.
 */
@Service
public class MessageDelivery {

	static final int MESSAGES_PER_RUN = 10;

	private final MessageQueue queue;
	private final RepairerMessageRepository messages;
	private final ClaimDirectory claims;
	private final RepairerGateway gateway;
	private final TransactionTemplate transactions;
	private final Duration timeout;
	private final ExecutorService calls = Executors.newVirtualThreadPerTaskExecutor();

	MessageDelivery(MessageQueue queue, RepairerMessageRepository messages, ClaimDirectory claims,
			RepairerGateway gateway, PlatformTransactionManager transactionManager, MessagingProperties properties) {
		this.queue = queue;
		this.messages = messages;
		this.claims = claims;
		this.gateway = gateway;
		this.transactions = new TransactionTemplate(transactionManager);
		this.timeout = properties.gatewayTimeout();
	}

	/** Attempts the messages due at {@code now}, at most 10. Returns how many were attempted. */
	public int deliverDue(Instant now) {
		int attempted = 0;
		while (attempted < MESSAGES_PER_RUN && Boolean.TRUE.equals(transactions.execute(status -> deliverNext(now)))) {
			attempted++;
		}
		return attempted;
	}

	private boolean deliverNext(Instant now) {
		Optional<Long> next = queue.lockNextDue(now);
		if (next.isEmpty()) {
			return false;
		}
		RepairerMessage message = messages.findById(next.get()).orElseThrow();
		RepairerDelivery delivery = new RepairerDelivery(message.getId(), message.getRepairerId(),
				claims.get(message.getClaimId()).number(), message.getBody());
		attempt(delivery).ifPresentOrElse(
				error -> message.recordFailedAttempt(error, now),
				() -> message.markDelivered(now));
		return true;
	}

	/** Calls the gateway, giving up after the timeout. Empty means delivered; otherwise the reason it wasn't. */
	private Optional<String> attempt(RepairerDelivery delivery) {
		Future<?> call = calls.submit(() -> gateway.send(delivery));
		try {
			call.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
			return Optional.empty();
		}
		catch (TimeoutException slow) {
			call.cancel(true);
			return Optional.of("No answer from the repairer's system within " + timeout.toMillis() + " ms");
		}
		catch (ExecutionException failed) {
			Throwable cause = failed.getCause();
			return Optional.of(Objects.requireNonNullElse(cause.getMessage(), cause.getClass().getSimpleName()));
		}
		catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			call.cancel(true);
			return Optional.of("Delivery was interrupted");
		}
	}

	@PreDestroy
	void stop() {
		calls.shutdownNow();
	}
}
