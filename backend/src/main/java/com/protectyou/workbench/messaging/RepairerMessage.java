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
