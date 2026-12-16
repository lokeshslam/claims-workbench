package com.protectyou.workbench.claims;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One stage change. fromStatus is null for the registration entry; changedBy is null for system entries. */
@Entity
@Table(name = "status_history")
public class StatusHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long claimId;

	@Enumerated(EnumType.STRING)
	private ClaimStatus fromStatus;

	@Enumerated(EnumType.STRING)
	private ClaimStatus toStatus;

	private String reason;

	private Long changedBy;

	private Instant changedAt;

	protected StatusHistory() {
	}

	StatusHistory(long claimId, ClaimStatus fromStatus, ClaimStatus toStatus, String reason, long changedBy,
			Instant changedAt) {
		this.claimId = claimId;
		this.fromStatus = fromStatus;
		this.toStatus = toStatus;
		this.reason = reason;
		this.changedBy = changedBy;
		this.changedAt = changedAt;
	}

	public Long getId() {
		return id;
	}

	public ClaimStatus getFromStatus() {
		return fromStatus;
	}

	public ClaimStatus getToStatus() {
		return toStatus;
	}

	public String getReason() {
		return reason;
	}

	public Long getChangedBy() {
		return changedBy;
	}

	public Instant getChangedAt() {
		return changedAt;
	}
}
