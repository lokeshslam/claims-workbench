package com.protectyou.workbench.assessments;

import java.util.Set;

import com.protectyou.workbench.shared.Money;

/**
 * An assessment as the adjuster submitted it, before the rules are applied.
 * liabilityPercent is only for PARTIAL; reserveReason and notes may be null.
 */
public record AssessmentDraft(
		Liability liability,
		Integer liabilityPercent,
		Money approvedAmount,
		Money reserve,
		String reserveReason,
		Set<String> acknowledgedWarnings,
		String notes) {
}
