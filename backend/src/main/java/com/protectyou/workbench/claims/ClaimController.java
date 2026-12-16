package com.protectyou.workbench.claims;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;

/**
 * Claim reads. Each method takes a CurrentAdjuster, which makes X-Adjuster-Id required
 * (design.md section 5) and documents the header in the contract.
 */
@RestController
@RequestMapping("/api/v1/claims")
class ClaimController {

	private final ClaimQueryService queries;

	ClaimController(ClaimQueryService queries) {
		this.queries = queries;
	}

	/** Method names become the contract's operationIds, so each one is unique across the API. */
	@GetMapping("/{claimId}")
	ClaimDetailResponse getClaim(@PathVariable long claimId, CurrentAdjuster adjuster) {
		return queries.detail(claimId);
	}

	@GetMapping("/{claimId}/estimates")
	List<EstimateResponse> listEstimates(@PathVariable long claimId, CurrentAdjuster adjuster) {
		return queries.estimates(claimId);
	}
}
