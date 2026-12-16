package com.protectyou.workbench.assessments;

import org.junit.jupiter.api.Test;

import com.protectyou.workbench.shared.Money;

import static org.assertj.core.api.Assertions.assertThat;

class PayableTest {

	@Test
	void paysTheApprovedAmountLessTheExcess() {
		assertThat(Payable.of(inr("60000"), 100, inr("5000"), inr("100000"))).isEqualTo(inr("55000"));
	}

	@Test
	void appliesAPartialLiabilityShareBeforeTheExcess() {
		assertThat(Payable.of(inr("80000"), 50, inr("5000"), inr("100000"))).isEqualTo(inr("35000"));
	}

	@Test
	void neverGoesBelowZero() {
		assertThat(Payable.of(inr("3000"), 100, inr("5000"), inr("100000"))).isEqualTo(Money.zero("INR"));
	}

	@Test
	void neverExceedsWhatIsOutstanding() {
		assertThat(Payable.of(inr("60000"), 100, inr("0"), inr("42500"))).isEqualTo(inr("42500"));
	}

	private static Money inr(String amount) {
		return Money.of(amount, "INR");
	}
}
