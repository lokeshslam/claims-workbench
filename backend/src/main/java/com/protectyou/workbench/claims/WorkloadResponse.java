package com.protectyou.workbench.claims;

import java.util.List;

import com.protectyou.workbench.shared.MoneyResponse;

/** Counts for every stage (zero-filled, lifecycle order) and totals per currency, INR first, never added together. */
public record WorkloadResponse(List<StageCount> byStatus, List<CurrencyTotals> totals) {

	public record StageCount(ClaimStatus status, long count) {
	}

	public record CurrencyTotals(String currency, long claims, MoneyResponse outstanding, MoneyResponse potential) {
	}
}
