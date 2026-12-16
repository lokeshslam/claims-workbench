package com.protectyou.workbench.assessments;

import java.time.Instant;
import java.util.List;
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

	/** Saves an assessment already checked by AssessmentRules. Runs inside the caller's transaction. */
	@Transactional
	public void record(long claimId, AssessmentDraft draft, int liabilityPercent, long adjusterId, Instant at) {
		assessments.save(new Assessment(claimId, draft, liabilityPercent, adjusterId, at));
	}

	/** A claim's assessments, newest (current) first. Amounts are in the claim's currency. */
	@Transactional(readOnly = true)
	public List<AssessmentView> list(long claimId, String currency) {
		return assessments.findByClaimIdOrderByCreatedAtDescIdDesc(claimId).stream()
				.map(assessment -> assessment.toView(currency))
				.toList();
	}

	/** Records a settlement payment. Runs inside the caller's transaction, with the stage change. */
	@Transactional
	public void recordPayment(long claimId, Money amount, String payee, long adjusterId, Instant at) {
		payments.save(new Payment(claimId, amount.amount(), payee, at, adjusterId));
	}
}
