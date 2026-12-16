package com.protectyou.workbench.policies;

import java.time.LocalDate;

import com.protectyou.workbench.shared.Money;

/**
 * Everything the coverage rules look at. latestEstimate is null before any estimate arrives.
 * beforeDecision is true while the claim is Open, Under review or Awaiting info.
 */
public record CoverageFacts(
		PolicyStatus policyStatus,
		LocalDate policyStart,
		LocalDate policyEnd,
		CoverType coverType,
		Money limit,
		Money excess,
		LocalDate incidentDate,
		LossType lossType,
		Money latestEstimate,
		Money reserve,
		boolean beforeDecision) {
}
