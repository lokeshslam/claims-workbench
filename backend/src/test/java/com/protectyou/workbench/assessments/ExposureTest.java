package com.protectyou.workbench.assessments;

import org.junit.jupiter.api.Test;

import com.protectyou.workbench.shared.CurrencyMismatchException;
import com.protectyou.workbench.shared.Money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExposureTest {

	@Test
	void outstandingIsTheReserveLessWhatHasBeenPaid() {
		Exposure exposure = Exposure.of(inr("70000"), inr("0"), inr("500000"), inr("5000"), false);

		assertThat(exposure.outstanding()).isEqualTo(inr("70000"));
	}

	@Test
	void potentialIsTheLimitLessExcessAndPayments() {
		Exposure exposure = Exposure.of(inr("70000"), inr("0"), inr("500000"), inr("5000"), false);

		assertThat(exposure.potential()).isEqualTo(inr("495000"));
	}

	@Test
	void accountsForPaymentsAlreadyMade() {
		Exposure exposure = Exposure.of(inr("45000"), inr("42500"), inr("400000"), inr("2500"), false);

		assertThat(exposure.outstanding()).isEqualTo(inr("2500"));
		assertThat(exposure.potential()).isEqualTo(inr("355000"));
	}

	@Test
	void neverGoesBelowZero() {
		Exposure exposure = Exposure.of(inr("100"), inr("150"), inr("2000"), inr("2500"), false);

		assertThat(exposure.outstanding()).isEqualTo(Money.zero("INR"));
		assertThat(exposure.potential()).isEqualTo(Money.zero("INR"));
	}

	@Test
	void showsNoExposureOnceDeclinedOrClosed() {
		Exposure exposure = Exposure.of(inr("18000"), inr("18000"), inr("350000"), inr("2000"), true);

		assertThat(exposure.reserve()).isEqualTo(inr("18000"));
		assertThat(exposure.paid()).isEqualTo(inr("18000"));
		assertThat(exposure.outstanding()).isEqualTo(Money.zero("INR"));
		assertThat(exposure.potential()).isEqualTo(Money.zero("INR"));
	}

	@Test
	void refusesToMixCurrencies() {
		assertThatThrownBy(() -> Exposure.of(inr("100"), inr("0"), Money.of("20000", "SGD"), Money.of("500", "SGD"), false))
				.isInstanceOf(CurrencyMismatchException.class);
	}

	private static Money inr(String amount) {
		return Money.of(amount, "INR");
	}
}
