package com.protectyou.workbench.claims;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.assessments.AssessmentDraft;
import com.protectyou.workbench.assessments.AssessmentRules;
import com.protectyou.workbench.assessments.AssessmentService;
import com.protectyou.workbench.claims.TransitionRequest.PaymentRequest;
import com.protectyou.workbench.policies.Severity;
import com.protectyou.workbench.policies.Warning;
import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.adjuster.Adjuster;
import com.protectyou.workbench.shared.adjuster.AdjusterRepository;
import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;
import com.protectyou.workbench.shared.error.NotFoundException;
import com.protectyou.workbench.shared.error.RuleViolationException;
import com.protectyou.workbench.shared.error.StaleVersionException;
import com.protectyou.workbench.shared.error.ValidationFailedException;

/**
 * Changes to claims. Each method is one transaction: either every write happens or none does.
 * Checks run in this order: version (409), lifecycle rules (422), required reason (422), payment (400/422).
 */
@Service
@Transactional
public class ClaimCommandService {

	private final ClaimRepository claims;
	private final StatusHistoryRepository history;
	private final ClaimEvaluator evaluator;
	private final AssessmentService assessments;
	private final AdjusterRepository adjusters;
	private final ClaimQueryService queries;
	private final Clock clock;

	ClaimCommandService(ClaimRepository claims, StatusHistoryRepository history, ClaimEvaluator evaluator,
			AssessmentService assessments, AdjusterRepository adjusters, ClaimQueryService queries, Clock clock) {
		this.claims = claims;
		this.history = history;
		this.evaluator = evaluator;
		this.assessments = assessments;
		this.adjusters = adjusters;
		this.queries = queries;
		this.clock = clock;
	}

	public ClaimDetailResponse transition(long claimId, TransitionRequest request, CurrentAdjuster adjuster) {
		Claim claim = findAtVersion(claimId, request.version());

		ClaimStatus from = claim.getStatus();
		ClaimStatus to = request.to();
		ClaimEvaluation evaluation = evaluator.evaluate(claim);
		StageOption option = ClaimLifecycle.option(from, to, evaluation.facts())
				.orElseThrow(() -> new RuleViolationException("TRANSITION_NOT_ALLOWED",
						"A claim that is " + describe(from) + " can't move to " + describe(to)));
		if (!option.allowed()) {
			throw new RuleViolationException(option.blockedCode(), option.blockedReason());
		}
		String reason = request.reason() == null || request.reason().isBlank() ? null : request.reason().strip();
		if (reason == null && ClaimLifecycle.requiresReason(from, to)) {
			throw new RuleViolationException("REASON_REQUIRED", "Give a reason for this change");
		}

		Instant now = clock.instant();
		if (to == ClaimStatus.SETTLED) {
			settle(claim, request.payment(), evaluation.exposure().outstanding(), adjuster, now);
		}
		else if (request.payment() != null) {
			throw new ValidationFailedException("payment", "Only allowed when settling");
		}

		claim.moveTo(to, adjuster.id(), now);
		if (to.isDeclinedOrClosed()) {
			claim.releaseReserve();
		}
		history.save(new StatusHistory(claimId, from, to, reason, adjuster.id(), now));
		// Write now: Hibernate's version check then turns a save racing ours into a 409 for this request.
		claims.flush();
		return queries.detail(claimId);
	}

	/**
	 * Records an assessment and the new reserve together. Checks: version (409), stage (422 WRONG_STAGE),
	 * then AssessmentRules (400/422) against the warnings the claim shows right now.
	 */
	public ClaimDetailResponse recordAssessment(long claimId, AssessmentRequest request, CurrentAdjuster adjuster) {
		Claim claim = findAtVersion(claimId, request.version());
		if (!claim.getStatus().allowsAssessment()) {
			throw new RuleViolationException("WRONG_STAGE",
					"Assessments can only be recorded while a claim is under review or awaiting info");
		}
		Set<String> toAcknowledge = evaluator.evaluate(claim).warnings().stream()
				.filter(warning -> warning.severity() == Severity.WARNING)
				.map(Warning::code)
				.collect(Collectors.toSet());
		AssessmentDraft draft = request.toDraft(claim.getCurrency());
		int liabilityPercent = AssessmentRules.check(draft, claim.reserve(), claim.paid(), toAcknowledge);

		Instant now = clock.instant();
		assessments.record(claimId, draft, liabilityPercent, adjuster.id(), now);
		claim.changeReserve(draft.reserve(), adjuster.id(), now);
		claims.flush();
		return queries.detail(claimId);
	}

	/** Loads the claim and refuses with 409 if the caller's version is out of date (ADR 0015). */
	private Claim findAtVersion(long claimId, long version) {
		Claim claim = claims.findById(claimId).orElseThrow(() -> new NotFoundException("claim", claimId));
		if (claim.getVersion() != version) {
			throw new StaleVersionException(claim.getVersion(), nameOf(claim.getUpdatedBy()), claim.getUpdatedAt());
		}
		return claim;
	}

	private void settle(Claim claim, PaymentRequest payment, Money outstanding, CurrentAdjuster adjuster, Instant now) {
		if (payment == null) {
			throw new ValidationFailedException("payment", "Required when settling");
		}
		Money amount = new Money(new BigDecimal(payment.amount()), claim.getCurrency());
		if (!amount.isGreaterThan(Money.zero(claim.getCurrency()))) {
			throw new ValidationFailedException("payment.amount", "Must be above zero");
		}
		if (amount.isGreaterThan(outstanding)) {
			throw new RuleViolationException("PAYMENT_EXCEEDS_OUTSTANDING", "The payment is more than the outstanding "
					+ outstanding.amount().toPlainString() + " " + outstanding.currency());
		}
		assessments.recordPayment(claim.getId(), amount, payment.payee().strip(), adjuster.id(), now);
		claim.addPayment(amount);
	}

	private String nameOf(Long adjusterId) {
		return adjusterId == null ? null : adjusters.findById(adjusterId).map(Adjuster::getName).orElse(null);
	}

	private static String describe(ClaimStatus status) {
		return status.name().toLowerCase(Locale.ROOT).replace('_', ' ');
	}
}
