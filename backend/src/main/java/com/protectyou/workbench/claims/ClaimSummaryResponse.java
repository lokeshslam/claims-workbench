package com.protectyou.workbench.claims;

import java.time.LocalDate;

import com.protectyou.workbench.shared.MoneyResponse;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;

/** One caseload row. warningCount counts Warnings only, not information such as "Excess applies". */
public record ClaimSummaryResponse(
		long id,
		String number,
		String claimantName,
		ClaimType type,
		ClaimStatus status,
		LocalDate incidentDate,
		long ageDays,
		AdjusterResponse assignedAdjuster,
		MoneyResponse outstanding,
		MoneyResponse potential,
		int warningCount) {
}
