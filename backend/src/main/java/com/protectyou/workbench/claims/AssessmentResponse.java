package com.protectyou.workbench.claims;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

import com.protectyou.workbench.assessments.Liability;
import com.protectyou.workbench.shared.MoneyResponse;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;

public record AssessmentResponse(
		long id,
		Liability liability,
		int liabilityPercent,
		MoneyResponse approvedAmount,
		MoneyResponse reserveAmount,
		@Schema(nullable = true) String reserveReason,
		List<String> acknowledgedWarnings,
		@Schema(nullable = true) String notes,
		AdjusterResponse createdBy,
		Instant createdAt) {
}
