package com.protectyou.workbench.claims;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.protectyou.workbench.shared.Money;

/** A repairer's estimate. Amounts are in the claim's currency, so the caller supplies it. */
@Entity
@Table(name = "repair_estimate")
public class RepairEstimate {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long claimId;

	private Long repairerId;

	private BigDecimal amount;

	private String description;

	private Instant receivedAt;

	protected RepairEstimate() {
	}

	RepairEstimate(long claimId, long repairerId, BigDecimal amount, String description, Instant receivedAt) {
		this.claimId = claimId;
		this.repairerId = repairerId;
		this.amount = amount;
		this.description = description;
		this.receivedAt = receivedAt;
	}

	public Money amountIn(String currency) {
		return new Money(amount, currency);
	}

	public Long getId() {
		return id;
	}

	public Long getRepairerId() {
		return repairerId;
	}

	public String getDescription() {
		return description;
	}

	public Instant getReceivedAt() {
		return receivedAt;
	}
}
