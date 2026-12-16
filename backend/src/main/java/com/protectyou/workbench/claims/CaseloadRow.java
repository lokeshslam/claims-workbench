package com.protectyou.workbench.claims;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.protectyou.workbench.policies.CoverType;
import com.protectyou.workbench.policies.LossType;
import com.protectyou.workbench.policies.PolicyStatus;

/** One caseload row as the SQL returns it: claim, adjuster, the policy facts the warnings need, exposure. */
record CaseloadRow(
		long id,
		String number,
		String claimantName,
		ClaimType type,
		ClaimStatus status,
		String currency,
		LocalDate incidentDate,
		Instant reportedAt,
		LossType lossType,
		BigDecimal reserve,
		long adjusterId,
		String adjusterName,
		PolicyStatus policyStatus,
		LocalDate policyStart,
		LocalDate policyEnd,
		CoverType coverType,
		BigDecimal limit,
		BigDecimal excess,
		BigDecimal latestEstimate,
		BigDecimal outstanding,
		BigDecimal potential) {
}
