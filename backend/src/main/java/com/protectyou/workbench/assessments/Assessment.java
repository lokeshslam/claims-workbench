package com.protectyou.workbench.assessments;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Mapped only as far as the read side needs. Slice 5 maps the rest when assessments are recorded. */
@Entity
@Table(name = "assessment")
class Assessment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long claimId;

	@Enumerated(EnumType.STRING)
	private Liability liability;

	private int liabilityPercent;

	private BigDecimal approvedAmount;

	private Instant createdAt;

	protected Assessment() {
	}

	Liability getLiability() {
		return liability;
	}

	int getLiabilityPercent() {
		return liabilityPercent;
	}

	BigDecimal getApprovedAmount() {
		return approvedAmount;
	}
}
