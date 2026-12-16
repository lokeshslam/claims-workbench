package com.protectyou.workbench.claims;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

import com.protectyou.workbench.shared.adjuster.AdjusterResponse;

/** One entry in a claim's history. from is null for registration; changedBy is null for system entries. */
public record StatusChangeResponse(
		long id,
		@Schema(nullable = true) ClaimStatus from,
		ClaimStatus to,
		@Schema(nullable = true) String reason,
		@Schema(nullable = true) AdjusterResponse changedBy,
		Instant changedAt) {
}
