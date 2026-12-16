package com.protectyou.workbench.assessments;

import java.time.Instant;
import java.util.List;

import com.protectyou.workbench.shared.Money;

/** What other modules may know about an assessment. reserveReason and notes may be null. */
public record AssessmentView(
		long id,
		Liability liability,
		int liabilityPercent,
		Money approvedAmount,
		Money reserveAmount,
		String reserveReason,
		List<String> acknowledgedWarnings,
		String notes,
		long createdBy,
		Instant createdAt) {
}
