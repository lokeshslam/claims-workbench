package com.protectyou.workbench.assessments;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The assessments module's public face. */
@Service
public class AssessmentService {

	private final AssessmentRepository assessments;

	AssessmentService(AssessmentRepository assessments) {
		this.assessments = assessments;
	}

	/** True when the current assessment accepts liability in full or in part. */
	@Transactional(readOnly = true)
	public boolean hasApprovingAssessment(long claimId) {
		return assessments.findFirstByClaimIdOrderByCreatedAtDescIdDesc(claimId)
				.map(assessment -> assessment.getLiability() != Liability.DECLINE)
				.orElse(false);
	}
}
