package com.protectyou.workbench.assessments;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "payment")
class Payment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long claimId;

	private BigDecimal amount;

	private String payee;

	private Instant paidAt;

	private Long createdBy;

	protected Payment() {
	}

	Payment(long claimId, BigDecimal amount, String payee, Instant paidAt, long createdBy) {
		this.claimId = claimId;
		this.amount = amount;
		this.payee = payee;
		this.paidAt = paidAt;
		this.createdBy = createdBy;
	}
}
