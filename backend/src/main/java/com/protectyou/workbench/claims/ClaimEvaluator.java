package com.protectyou.workbench.claims;

import java.util.List;

import org.springframework.stereotype.Component;

import com.protectyou.workbench.assessments.AssessmentService;
import com.protectyou.workbench.assessments.Exposure;
import com.protectyou.workbench.policies.CoverageChecker;
import com.protectyou.workbench.policies.CoverageFacts;
import com.protectyou.workbench.policies.PolicyService;
import com.protectyou.workbench.policies.PolicySummary;
import com.protectyou.workbench.policies.Warning;
import com.protectyou.workbench.shared.Money;

/**
 * Applies the coverage, exposure and lifecycle rules to a claim. Reads and stage changes both use this,
 * so the stages the page offers are exactly the ones a move is checked against.
 */
@Component
class ClaimEvaluator {

	private final RepairEstimateRepository repairEstimates;
	private final PolicyService policies;
	private final AssessmentService assessments;

	ClaimEvaluator(RepairEstimateRepository repairEstimates, PolicyService policies, AssessmentService assessments) {
		this.repairEstimates = repairEstimates;
		this.policies = policies;
		this.assessments = assessments;
	}

	ClaimEvaluation evaluate(Claim claim) {
		ClaimStatus status = claim.getStatus();
		PolicySummary policy = policies.summary(claim.getPolicyId());
		Money latestEstimate = repairEstimates.findFirstByClaimIdOrderByReceivedAtDescIdDesc(claim.getId())
				.map(estimate -> estimate.amountIn(claim.getCurrency()))
				.orElse(null);

		List<Warning> warnings = CoverageChecker.check(new CoverageFacts(policy.status(), policy.startDate(),
				policy.endDate(), policy.coverType(), policy.limit(), policy.excess(), claim.getIncidentDate(),
				claim.getLossType(), latestEstimate, claim.reserve(), status.isBeforeDecision()));
		Exposure exposure = Exposure.of(claim.reserve(), claim.paid(), policy.limit(), policy.excess(),
				status.isDeclinedOrClosed());
		Money zero = Money.zero(claim.getCurrency());
		LifecycleFacts facts = new LifecycleFacts(
				assessments.hasApprovingAssessment(claim.getId()),
				claim.reserve().isGreaterThan(zero),
				exposure.outstanding().isGreaterThan(zero));
		// A payment is only suggested where it can be made: when settling an Approved claim.
		Money payable = status == ClaimStatus.APPROVED
				? assessments.payable(claim.getId(), policy.excess(), exposure.outstanding()).orElse(null)
				: null;

		return new ClaimEvaluation(policy, latestEstimate, warnings, exposure, facts,
				ClaimLifecycle.options(status, facts), payable);
	}
}
