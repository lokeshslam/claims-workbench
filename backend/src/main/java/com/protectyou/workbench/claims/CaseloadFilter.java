package com.protectyou.workbench.claims;

import java.util.List;

/**
 * A validated caseload request. assigneeId and type are null when not filtered; search is null when blank.
 * sortExpression comes from CaseloadQuery.SORTS, never from request text.
 */
record CaseloadFilter(
		Long assigneeId,
		List<ClaimStatus> statuses,
		ClaimType type,
		String search,
		String sortExpression,
		boolean descending,
		int page,
		int size) {
}
