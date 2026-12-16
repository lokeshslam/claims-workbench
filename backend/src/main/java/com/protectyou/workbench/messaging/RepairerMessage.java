package com.protectyou.workbench.messaging;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A message to or from the claim's repairer. The row is also the delivery queue (ADR 0007): an outbound message is
 * due while it is Sending and its next attempt time has passed.
 */
@Entity
@Table(name = "repairer_message")
public class RepairerMessage {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long claimId;

	private Long repairerId;

	@Enumerated(EnumType.STRING)
	private MessageDirection direction;

	private String body;

	@Enumerated(EnumType.STRING)
	@Column(name = "delivery_status")
	private DeliveryStatus status;

	private int attempts;

	private Instant nextAttemptAt;

	private String lastError;

	private String idempotencyKey;

	private Long createdBy;

	private Instant createdAt;

	private Instant deliveredAt;

	protected RepairerMessage() {
	}

	static RepairerMessage inbound(long claimId, long repairerId, String body, Instant now) {
		RepairerMessage message = new RepairerMessage();
		message.claimId = claimId;
		message.repairerId = repairerId;
		message.direction = MessageDirection.INBOUND;
		message.body = body;
		message.status = DeliveryStatus.RECEIVED;
		message.createdAt = now;
		return message;
	}

	void markDelivered(Instant now) {
		attempts++;
		status = DeliveryStatus.DELIVERED;
		deliveredAt = now;
		nextAttemptAt = null;
		lastError = null;
	}

	/** Schedules the next attempt, or marks the message Failed once the retry schedule runs out (design.md section 6). */
	void recordFailedAttempt(String error, Instant now) {
		attempts++;
		lastError = error;
		RetrySchedule.waitAfter(attempts).ifPresentOrElse(
				wait -> nextAttemptAt = now.plus(wait),
				() -> {
					status = DeliveryStatus.FAILED;
					nextAttemptAt = null;
				});
	}

	/** Sends a Failed message again from the start. */
	void requeue(Instant now) {
		status = DeliveryStatus.SENDING;
		attempts = 0;
		lastError = null;
		nextAttemptAt = now;
	}

	public Long getId() {
		return id;
	}

	public Long getClaimId() {
		return claimId;
	}

	public Long getRepairerId() {
		return repairerId;
	}

	public MessageDirection getDirection() {
		return direction;
	}

	public String getBody() {
		return body;
	}

	public DeliveryStatus getStatus() {
		return status;
	}

	public int getAttempts() {
		return attempts;
	}

	public String getLastError() {
		return lastError;
	}

	public Long getCreatedBy() {
		return createdBy;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getDeliveredAt() {
		return deliveredAt;
	}
}
