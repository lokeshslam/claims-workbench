package com.protectyou.workbench.claims;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.protectyou.workbench.claims.ClaimStatus.APPROVED;
import static com.protectyou.workbench.claims.ClaimStatus.AWAITING_INFO;
import static com.protectyou.workbench.claims.ClaimStatus.CLOSED;
import static com.protectyou.workbench.claims.ClaimStatus.DECLINED;
import static com.protectyou.workbench.claims.ClaimStatus.OPEN;
import static com.protectyou.workbench.claims.ClaimStatus.SETTLED;
import static com.protectyou.workbench.claims.ClaimStatus.UNDER_REVIEW;

/**
 * Which stages a claim can move to, and why a move is blocked (design.md section 2.4).
 * The server is the only place these rules live; the UI shows what it is given.
 * Reasons required for Declined and reopen are asked for when moving (slice 4); they never block the option.
 */
public final class ClaimLifecycle {

	private static final Map<ClaimStatus, List<ClaimStatus>> NEXT = Map.of(
			OPEN, List.of(UNDER_REVIEW),
			UNDER_REVIEW, List.of(AWAITING_INFO, APPROVED, DECLINED),
			AWAITING_INFO, List.of(UNDER_REVIEW),
			APPROVED, List.of(SETTLED),
			DECLINED, List.of(CLOSED),
			SETTLED, List.of(CLOSED),
			CLOSED, List.of(UNDER_REVIEW));

	private ClaimLifecycle() {
	}

	public static List<StageOption> options(ClaimStatus from, LifecycleFacts facts) {
		return NEXT.get(from).stream().map(to -> option(to, facts)).toList();
	}

	/** The option for moving from one stage to another, or empty when it isn't a next stage at all. */
	public static Optional<StageOption> option(ClaimStatus from, ClaimStatus to, LifecycleFacts facts) {
		return options(from, facts).stream().filter(option -> option.to() == to).findFirst();
	}

	/** Declining and reopening need a written reason (design.md section 2.4). */
	public static boolean requiresReason(ClaimStatus from, ClaimStatus to) {
		return to == DECLINED || (from == CLOSED && to == UNDER_REVIEW);
	}

	private static StageOption option(ClaimStatus to, LifecycleFacts facts) {
		if (to == APPROVED && !facts.hasApprovingAssessment()) {
			return StageOption.blocked(to, "ASSESSMENT_REQUIRED", "Record an assessment that accepts liability first");
		}
		if (to == APPROVED && !facts.reserveAboveZero()) {
			return StageOption.blocked(to, "TRANSITION_NOT_ALLOWED", "Set a reserve above zero first");
		}
		if (to == SETTLED && !facts.hasOutstanding()) {
			return StageOption.blocked(to, "TRANSITION_NOT_ALLOWED", "Nothing is outstanding to pay");
		}
		return StageOption.allowed(to);
	}
}
