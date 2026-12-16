package com.protectyou.workbench.claims;

import java.util.List;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;

/**
 * Claim endpoints. Each method takes a CurrentAdjuster, which makes X-Adjuster-Id required
 * (design.md section 5) and documents the header in the contract.
 */
@RestController
@RequestMapping("/api/v1/claims")
class ClaimController {

	private final ClaimQueryService queries;
	private final ClaimCommandService commands;

	ClaimController(ClaimQueryService queries, ClaimCommandService commands) {
		this.queries = queries;
		this.commands = commands;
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

	@GetMapping("/{claimId}/history")
	List<StatusChangeResponse> listHistory(@PathVariable long claimId, CurrentAdjuster adjuster) {
		return queries.history(claimId);
	}

	@GetMapping("/{claimId}/assessments")
	List<AssessmentResponse> listAssessments(@PathVariable long claimId, CurrentAdjuster adjuster) {
		return queries.assessments(claimId);
	}

	@PostMapping("/{claimId}/assessments")
	@ResponseStatus(HttpStatus.CREATED)
	ClaimDetailResponse recordAssessment(@PathVariable long claimId, CurrentAdjuster adjuster,
			@Valid @RequestBody AssessmentRequest request) {
		return commands.recordAssessment(claimId, request, adjuster);
	}

	/** CurrentAdjuster comes before the body, so a missing header is 401 even when the body is also invalid. */
	@PostMapping("/{claimId}/transitions")
	ClaimDetailResponse moveClaim(@PathVariable long claimId, CurrentAdjuster adjuster,
			@Valid @RequestBody TransitionRequest request) {
		return commands.transition(claimId, request, adjuster);
	}
}
