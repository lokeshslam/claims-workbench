package com.protectyou.workbench.policies;

import java.time.LocalDate;

import com.protectyou.workbench.shared.Money;

/** What other modules may know about a policy. vehicleRegistration is null for property policies. */
public record PolicySummary(
		long id,
		String number,
		String holderName,
		String vehicleRegistration,
		CoverType coverType,
		LocalDate startDate,
		LocalDate endDate,
		PolicyStatus status,
		Money limit,
		Money excess) {
}
