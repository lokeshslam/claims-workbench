package com.protectyou.workbench.assessments;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.error.RuleViolationException;
import com.protectyou.workbench.shared.error.ValidationFailedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AssessmentRulesTest {

	@Test
	void storesFullLiabilityAsOneHundredPercent() {
		assertThat(check(draft())).isEqualTo(100);
	}

	@Test
	void storesADeclineAsZeroPercent() {
		assertThat(check(draft().liability(Liability.DECLINE).approved("0"))).isEqualTo(0);
	}

	@Test
	void keepsThePercentageForPartialLiability() {
		assertThat(check(draft().liability(Liability.PARTIAL).percent(50))).isEqualTo(50);
	}

	@Test
	void requiresAPercentageFrom1To99ForPartialLiability() {
		assertInvalidField(draft().liability(Liability.PARTIAL), "liabilityPercent");
		assertInvalidField(draft().liability(Liability.PARTIAL).percent(0), "liabilityPercent");
		assertInvalidField(draft().liability(Liability.PARTIAL).percent(100), "liabilityPercent");
	}

	@Test
	void refusesAPercentageForFullOrNoLiability() {
		assertInvalidField(draft().percent(50), "liabilityPercent");
		assertInvalidField(draft().liability(Liability.DECLINE).approved("0").percent(10), "liabilityPercent");
	}

	@Test
	void refusesAnApprovedAmountWhenDeclining() {
		assertInvalidField(draft().liability(Liability.DECLINE).approved("1000"), "approvedAmount");
	}

	@Test
	void refusesAReserveBelowWhatIsAlreadyPaid() {
		DraftBuilder draft = draft().reserve("40000").reason("Lower after review").paid("42500");

		assertInvalidField(draft, "reserveAmount");
	}

	@Test
	void requiresAReasonToChangeTheReserve() {
		assertThatThrownBy(() -> check(draft().reserve("85000")))
				.isInstanceOfSatisfying(RuleViolationException.class,
						violation -> assertThat(violation.code()).isEqualTo("REASON_REQUIRED"));
	}

	@Test
	void needsNoReasonWhenTheReserveIsUnchanged() {
		assertThat(check(draft().reserve("70000"))).isEqualTo(100);
	}

	@Test
	void requiresEveryWarningToBeAcknowledged() {
		DraftBuilder draft = draft()
				.mustAcknowledge("ESTIMATE_EXCEEDS_RESERVE", "LOSS_NOT_COVERED")
				.acknowledge("LOSS_NOT_COVERED");

		assertThatThrownBy(() -> check(draft))
				.isInstanceOfSatisfying(RuleViolationException.class, violation -> {
					assertThat(violation.code()).isEqualTo("WARNINGS_NOT_ACKNOWLEDGED");
					assertThat(violation.properties()).containsEntry("missing", List.of("ESTIMATE_EXCEEDS_RESERVE"));
				});
	}

	private static int check(DraftBuilder draft) {
		return AssessmentRules.check(draft.build(), inr(draft.currentReserve), inr(draft.paid), draft.mustAcknowledge);
	}

	private static void assertInvalidField(DraftBuilder draft, String field) {
		assertThatThrownBy(() -> check(draft))
				.isInstanceOfSatisfying(ValidationFailedException.class,
						invalid -> assertThat(invalid.field()).isEqualTo(field));
	}

	private static DraftBuilder draft() {
		return new DraftBuilder();
	}

	private static Money inr(String amount) {
		return Money.of(amount, "INR");
	}

	/** Defaults: accept in full, approve ₹85,000, keep the ₹70,000 reserve, nothing paid, no warnings to acknowledge. */
	private static final class DraftBuilder {

		private Liability liability = Liability.ACCEPT;
		private Integer percent;
		private String approved = "85000";
		private String reserve = "70000";
		private String reason;
		private Set<String> acknowledged = Set.of();
		private Set<String> mustAcknowledge = Set.of();
		private final String currentReserve = "70000";
		private String paid = "0";

		DraftBuilder liability(Liability value) {
			liability = value;
			return this;
		}

		DraftBuilder percent(int value) {
			percent = value;
			return this;
		}

		DraftBuilder approved(String value) {
			approved = value;
			return this;
		}

		DraftBuilder reserve(String value) {
			reserve = value;
			return this;
		}

		DraftBuilder reason(String value) {
			reason = value;
			return this;
		}

		DraftBuilder paid(String value) {
			paid = value;
			return this;
		}

		DraftBuilder acknowledge(String... codes) {
			acknowledged = Set.of(codes);
			return this;
		}

		DraftBuilder mustAcknowledge(String... codes) {
			mustAcknowledge = Set.of(codes);
			return this;
		}

		AssessmentDraft build() {
			return new AssessmentDraft(liability, percent, inr(approved), inr(reserve), reason, acknowledged, null);
		}
	}
}
