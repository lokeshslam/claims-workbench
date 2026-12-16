package com.protectyou.workbench.assessments;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.error.RuleViolationException;
import com.protectyou.workbench.shared.error.ValidationFailedException;

/**
 * The rules for recording an assessment (design.md section 2.5). Pure: everything it needs is passed in.
 * Returns the liability percent to store (Accept 100, Decline 0, Partial as given) or throws the first problem.
 */
public final class AssessmentRules {

	private AssessmentRules() {
	}

	public static int check(AssessmentDraft draft, Money currentReserve, Money paid, Set<String> warningsToAcknowledge) {
		int percent = liabilityPercent(draft);

		if (draft.liability() == Liability.DECLINE
				&& draft.approvedAmount().isGreaterThan(Money.zero(draft.approvedAmount().currency()))) {
			throw new ValidationFailedException("approvedAmount", "Must be 0 when declining");
		}
		if (paid.isGreaterThan(draft.reserve())) {
			throw new ValidationFailedException("reserveAmount",
					"Can't be less than the " + paid.amount().toPlainString() + " " + paid.currency() + " already paid");
		}
		boolean reserveChanged = !draft.reserve().equals(currentReserve);
		if (reserveChanged && (draft.reserveReason() == null || draft.reserveReason().isBlank())) {
			throw new RuleViolationException("REASON_REQUIRED", "Give a reason for changing the reserve");
		}

		List<String> missing = warningsToAcknowledge.stream()
				.filter(code -> !draft.acknowledgedWarnings().contains(code))
				.sorted()
				.toList();
		if (!missing.isEmpty()) {
			throw new RuleViolationException("WARNINGS_NOT_ACKNOWLEDGED",
					"Acknowledge every warning before recording the assessment", Map.of("missing", missing));
		}
		return percent;
	}

	private static int liabilityPercent(AssessmentDraft draft) {
		Integer percent = draft.liabilityPercent();
		return switch (draft.liability()) {
			case ACCEPT, DECLINE -> {
				if (percent != null) {
					throw new ValidationFailedException("liabilityPercent", "Only for partial liability");
				}
				yield draft.liability() == Liability.ACCEPT ? 100 : 0;
			}
			case PARTIAL -> {
				if (percent == null || percent < 1 || percent > 99) {
					throw new ValidationFailedException("liabilityPercent",
							"Must be between 1 and 99 for partial liability");
				}
				yield percent;
			}
		};
	}
}
