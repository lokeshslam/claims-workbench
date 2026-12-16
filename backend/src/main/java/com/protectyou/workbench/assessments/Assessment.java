package com.protectyou.workbench.assessments;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.protectyou.workbench.shared.Money;

/** An adjuster's decision on a claim. Never edited: each new assessment becomes the current one (ADR 0006). */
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

	private BigDecimal reserveAmount;

	private String reserveReason;

	/** text[] in the schema. Hibernate maps Java arrays to SQL arrays on PostgreSQL. */
	private String[] acknowledgedWarnings;

	private String notes;

	private Long createdBy;

	private Instant createdAt;

	protected Assessment() {
	}

	Assessment(long claimId, AssessmentDraft draft, int liabilityPercent, long createdBy, Instant createdAt) {
		this.claimId = claimId;
		this.liability = draft.liability();
		this.liabilityPercent = liabilityPercent;
		this.approvedAmount = draft.approvedAmount().amount();
		this.reserveAmount = draft.reserve().amount();
		this.reserveReason = draft.reserveReason();
		this.acknowledgedWarnings = draft.acknowledgedWarnings().stream().sorted().toArray(String[]::new);
		this.notes = draft.notes();
		this.createdBy = createdBy;
		this.createdAt = createdAt;
	}

	AssessmentView toView(String currency) {
		return new AssessmentView(id, liability, liabilityPercent, new Money(approvedAmount, currency),
				new Money(reserveAmount, currency), reserveReason, List.of(acknowledgedWarnings), notes, createdBy,
				createdAt);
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
