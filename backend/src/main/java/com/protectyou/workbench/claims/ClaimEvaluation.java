package com.protectyou.workbench.claims;

import java.util.List;

import com.protectyou.workbench.assessments.Exposure;
import com.protectyou.workbench.policies.PolicySummary;
import com.protectyou.workbench.policies.Warning;
import com.protectyou.workbench.shared.Money;

/** The rules applied to one claim. latestEstimate and payable are null when there is none. */
record ClaimEvaluation(
		PolicySummary policy,
		Money latestEstimate,
		List<Warning> warnings,
		Exposure exposure,
		LifecycleFacts facts,
		List<StageOption> nextStages,
		Money payable) {
}
