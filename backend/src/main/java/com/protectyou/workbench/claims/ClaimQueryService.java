package com.protectyou.workbench.claims;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.assessments.AssessmentService;
import com.protectyou.workbench.assessments.Exposure;
import com.protectyou.workbench.claims.ClaimDetailResponse.ClaimantResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.IncidentResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.MoneySummaryResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.PolicyResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.StageOptionResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.WarningResponse;
import com.protectyou.workbench.policies.CoverageChecker;
import com.protectyou.workbench.policies.CoverageFacts;
import com.protectyou.workbench.policies.PolicyService;
import com.protectyou.workbench.policies.PolicySummary;
import com.protectyou.workbench.policies.Warning;
import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.MoneyResponse;
import com.protectyou.workbench.shared.adjuster.AdjusterRepository;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;
import com.protectyou.workbench.shared.error.NotFoundException;
import com.protectyou.workbench.shared.repairer.Repairer;
import com.protectyou.workbench.shared.repairer.RepairerRepository;
import com.protectyou.workbench.shared.repairer.RepairerResponse;

/**
 * Builds the claim page's data. The claims module coordinates: it asks policies for the policy and
 * assessments for the approval fact, then applies the coverage, exposure and lifecycle rules.
 */
@Service
@Transactional(readOnly = true)
public class ClaimQueryService {

	private final ClaimRepository claims;
	private final RepairEstimateRepository repairEstimates;
	private final PolicyService policies;
	private final AssessmentService assessments;
	private final AdjusterRepository adjusters;
	private final RepairerRepository repairers;

	ClaimQueryService(ClaimRepository claims, RepairEstimateRepository repairEstimates, PolicyService policies,
			AssessmentService assessments, AdjusterRepository adjusters, RepairerRepository repairers) {
		this.claims = claims;
		this.repairEstimates = repairEstimates;
		this.policies = policies;
		this.assessments = assessments;
		this.adjusters = adjusters;
		this.repairers = repairers;
	}

	public ClaimDetailResponse detail(long claimId) {
		Claim claim = find(claimId);
		ClaimStatus status = claim.getStatus();
		PolicySummary policy = policies.summary(claim.getPolicyId());
		Money latestEstimate = repairEstimates.findFirstByClaimIdOrderByReceivedAtDescIdDesc(claimId)
				.map(estimate -> estimate.amountIn(claim.getCurrency()))
				.orElse(null);

		List<Warning> warnings = CoverageChecker.check(new CoverageFacts(policy.status(), policy.startDate(),
				policy.endDate(), policy.coverType(), policy.limit(), policy.excess(), claim.getIncidentDate(),
				claim.getLossType(), latestEstimate, claim.reserve(), status.isBeforeDecision()));
		Exposure exposure = Exposure.of(claim.reserve(), claim.paid(), policy.limit(), policy.excess(),
				status.isDeclinedOrClosed());
		Money zero = Money.zero(claim.getCurrency());
		List<StageOption> nextStages = ClaimLifecycle.options(status, new LifecycleFacts(
				assessments.hasApprovingAssessment(claimId),
				claim.reserve().isGreaterThan(zero),
				exposure.outstanding().isGreaterThan(zero)));

		return new ClaimDetailResponse(
				claim.getId(), claim.getNumber(), claim.getType(), status, claim.getMarket(), claim.getCurrency(),
				claim.getVersion(), claim.getReportedAt(),
				adjuster(claim.getAssignedAdjusterId()),
				claim.getRepairerId() == null ? null : repairer(claim.getRepairerId()),
				new ClaimantResponse(claim.getClaimantName(), claim.getClaimantPhone(), claim.getClaimantEmail()),
				new IncidentResponse(claim.getIncidentDate(), claim.getIncidentLocation(), claim.getLossType(),
						claim.getIncidentDescription()),
				PolicyResponse.from(policy),
				new MoneySummaryResponse(MoneyResponse.of(exposure.reserve()), MoneyResponse.of(exposure.paid()),
						MoneyResponse.of(exposure.outstanding()), MoneyResponse.of(exposure.potential()),
						MoneyResponse.ofNullable(latestEstimate)),
				warnings.stream().map(WarningResponse::from).toList(),
				nextStages.stream().map(StageOptionResponse::from).toList());
	}

	public List<EstimateResponse> estimates(long claimId) {
		Claim claim = find(claimId);
		List<RepairEstimate> rows = repairEstimates.findByClaimIdOrderByReceivedAtDescIdDesc(claimId);
		Map<Long, RepairerResponse> repairersById = repairers
				.findAllById(rows.stream().map(RepairEstimate::getRepairerId).distinct().toList())
				.stream()
				.collect(Collectors.toMap(Repairer::getId, RepairerResponse::from));
		return rows.stream()
				.map(estimate -> new EstimateResponse(estimate.getId(),
						MoneyResponse.of(estimate.amountIn(claim.getCurrency())), estimate.getDescription(),
						estimate.getReceivedAt(), repairersById.get(estimate.getRepairerId())))
				.toList();
	}

	private Claim find(long claimId) {
		return claims.findById(claimId).orElseThrow(() -> new NotFoundException("claim", claimId));
	}

	private AdjusterResponse adjuster(long adjusterId) {
		return adjusters.findById(adjusterId)
				.map(adjuster -> new AdjusterResponse(adjuster.getId(), adjuster.getName()))
				.orElseThrow(() -> new IllegalStateException("Claim refers to missing adjuster " + adjusterId));
	}

	private RepairerResponse repairer(long repairerId) {
		return repairers.findById(repairerId)
				.map(RepairerResponse::from)
				.orElseThrow(() -> new IllegalStateException("Claim refers to missing repairer " + repairerId));
	}
}
