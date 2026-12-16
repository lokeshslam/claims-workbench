package com.protectyou.workbench.claims;

import java.util.List;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
	private final CaseloadService caseload;

	ClaimController(ClaimQueryService queries, ClaimCommandService commands, CaseloadService caseload) {
		this.queries = queries;
		this.commands = commands;
		this.caseload = caseload;
	}

	/** The caseload (design.md section 5). Defaults: my claims, every stage, longest-waiting first, 20 per page. */
	@GetMapping
	CaseloadPageResponse listClaims(CurrentAdjuster adjuster,
			@RequestParam(defaultValue = "me") String assignedTo,
			@RequestParam(required = false) List<ClaimStatus> status,
			@RequestParam(required = false) ClaimType type,
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "age,desc") String sort,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return caseload.list(adjuster, assignedTo, status, type, q, sort, page, size);
	}

	/** A literal path, so Spring prefers it over /{claimId}. Ignores the list's filters (Mine or All only). */
	@GetMapping("/workload")
	WorkloadResponse getWorkload(CurrentAdjuster adjuster, @RequestParam(defaultValue = "me") String assignedTo) {
		return caseload.workload(adjuster, assignedTo);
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
