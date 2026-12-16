package com.protectyou.workbench.assessments;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.shared.Money;

/** The assessments module's public face. */
@Service
public class AssessmentService {

	private final AssessmentRepository assessments;
	private final PaymentRepository payments;

	AssessmentService(AssessmentRepository assessments, PaymentRepository payments) {
		this.assessments = assessments;
		this.payments = payments;
	}

	/** True when the current assessment accepts liability in full or in part. */
	@Transactional(readOnly = true)
	public boolean hasApprovingAssessment(long claimId) {
		return assessments.findFirstByClaimIdOrderByCreatedAtDescIdDesc(claimId)
				.map(assessment -> assessment.getLiability() != Liability.DECLINE)
				.orElse(false);
	}

	/** What to pay on settlement, from the current assessment; empty when no assessment accepts liability. */
	@Transactional(readOnly = true)
	public Optional<Money> payable(long claimId, Money excess, Money outstanding) {
		return assessments.findFirstByClaimIdOrderByCreatedAtDescIdDesc(claimId)
				.filter(assessment -> assessment.getLiability() != Liability.DECLINE)
				.map(assessment -> Payable.of(new Money(assessment.getApprovedAmount(), excess.currency()),
						assessment.getLiabilityPercent(), excess, outstanding));
	}

	/** Records a settlement payment. Runs inside the caller's transaction, with the stage change. */
	@Transactional
	public void recordPayment(long claimId, Money amount, String payee, long adjusterId, Instant at) {
		payments.save(new Payment(claimId, amount.amount(), payee, at, adjusterId));
	}
}
