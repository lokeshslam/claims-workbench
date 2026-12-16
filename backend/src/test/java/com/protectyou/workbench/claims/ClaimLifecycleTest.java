package com.protectyou.workbench.claims;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static com.protectyou.workbench.claims.ClaimStatus.APPROVED;
import static com.protectyou.workbench.claims.ClaimStatus.AWAITING_INFO;
import static com.protectyou.workbench.claims.ClaimStatus.CLOSED;
import static com.protectyou.workbench.claims.ClaimStatus.DECLINED;
import static com.protectyou.workbench.claims.ClaimStatus.OPEN;
import static com.protectyou.workbench.claims.ClaimStatus.SETTLED;
import static com.protectyou.workbench.claims.ClaimStatus.UNDER_REVIEW;
import static org.assertj.core.api.Assertions.assertThat;

class ClaimLifecycleTest {

	private static final LifecycleFacts ALL_MET = new LifecycleFacts(true, true, true);
	private static final LifecycleFacts NONE_MET = new LifecycleFacts(false, false, false);

	@Test
	void offersTheNextStagesFromTheDesign() {
		Map<ClaimStatus, List<ClaimStatus>> expected = Map.of(
				OPEN, List.of(UNDER_REVIEW),
				UNDER_REVIEW, List.of(AWAITING_INFO, APPROVED, DECLINED),
				AWAITING_INFO, List.of(UNDER_REVIEW),
				APPROVED, List.of(SETTLED),
				DECLINED, List.of(CLOSED),
				SETTLED, List.of(CLOSED),
				CLOSED, List.of(UNDER_REVIEW));

		for (ClaimStatus from : ClaimStatus.values()) {
			assertThat(ClaimLifecycle.options(from, ALL_MET).stream().map(StageOption::to).toList())
					.as("next stages from %s", from)
					.containsExactlyElementsOf(expected.get(from));
		}
	}

	@Test
	void blocksApprovalUntilAnAssessmentAcceptsLiability() {
		StageOption approve = option(UNDER_REVIEW, APPROVED, new LifecycleFacts(false, true, true));

		assertThat(approve.allowed()).isFalse();
		assertThat(approve.blockedCode()).isEqualTo("ASSESSMENT_REQUIRED");
		assertThat(approve.blockedReason()).isEqualTo("Record an assessment that accepts liability first");
	}

	@Test
	void blocksApprovalWithoutAReserve() {
		StageOption approve = option(UNDER_REVIEW, APPROVED, new LifecycleFacts(true, false, true));

		assertThat(approve.allowed()).isFalse();
		assertThat(approve.blockedCode()).isEqualTo("TRANSITION_NOT_ALLOWED");
		assertThat(approve.blockedReason()).isEqualTo("Set a reserve above zero first");
	}

	@Test
	void allowsApprovalWhenBothAreInPlace() {
		StageOption approve = option(UNDER_REVIEW, APPROVED, ALL_MET);

		assertThat(approve.allowed()).isTrue();
		assertThat(approve.blockedCode()).isNull();
		assertThat(approve.blockedReason()).isNull();
	}

	@Test
	void blocksSettlementWhenNothingIsOutstanding() {
		StageOption settle = option(APPROVED, SETTLED, new LifecycleFacts(true, true, false));

		assertThat(settle.allowed()).isFalse();
		assertThat(settle.blockedCode()).isEqualTo("TRANSITION_NOT_ALLOWED");
		assertThat(settle.blockedReason()).isEqualTo("Nothing is outstanding to pay");
	}

	@Test
	void requiresAReasonToDeclineOrReopen() {
		assertThat(ClaimLifecycle.requiresReason(UNDER_REVIEW, DECLINED)).isTrue();
		assertThat(ClaimLifecycle.requiresReason(CLOSED, UNDER_REVIEW)).isTrue();
		assertThat(ClaimLifecycle.requiresReason(OPEN, UNDER_REVIEW)).isFalse();
		assertThat(ClaimLifecycle.requiresReason(UNDER_REVIEW, APPROVED)).isFalse();
	}

	@Test
	void neverBlocksTheOtherMoves() {
		for (ClaimStatus from : ClaimStatus.values()) {
			ClaimLifecycle.options(from, NONE_MET).stream()
					.filter(option -> option.to() != APPROVED && option.to() != SETTLED)
					.forEach(option -> assertThat(option.allowed()).as("%s -> %s", from, option.to()).isTrue());
		}
	}

	private static StageOption option(ClaimStatus from, ClaimStatus to, LifecycleFacts facts) {
		return ClaimLifecycle.options(from, facts).stream()
				.filter(option -> option.to() == to)
				.findFirst()
				.orElseThrow();
	}
}
