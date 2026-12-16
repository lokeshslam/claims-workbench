package com.protectyou.workbench.shared;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

	@Test
	void keepsExactlyTwoDecimalPlaces() {
		assertThat(Money.of("1500", "INR")).isEqualTo(Money.of("1500.00", "INR"));
		assertThat(Money.of("1500", "INR").amount().toPlainString()).isEqualTo("1500.00");
	}

	@Test
	void rejectsMoreThanTwoDecimalPlacesInsteadOfRounding() {
		assertThatThrownBy(() -> Money.of("10.005", "INR"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("more than 2 decimal places");
	}

	@Test
	void rejectsACurrencyThatIsNotAThreeLetterCode() {
		assertThatThrownBy(() -> Money.of("10", "inr")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> Money.of("10", "RUPEE")).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void addsAndSubtractsInTheSameCurrency() {
		Money reserve = Money.of("70000", "INR");

		assertThat(reserve.minus(Money.of("12500.50", "INR"))).isEqualTo(Money.of("57499.50", "INR"));
		assertThat(reserve.plus(Money.of("0.50", "INR"))).isEqualTo(Money.of("70000.50", "INR"));
	}

	@Test
	void refusesToCombineDifferentCurrencies() {
		Money rupees = Money.of("100", "INR");
		Money dollars = Money.of("100", "SGD");

		assertThatThrownBy(() -> rupees.plus(dollars))
				.isInstanceOf(CurrencyMismatchException.class)
				.hasMessage("Cannot combine INR with SGD");
		assertThatThrownBy(() -> rupees.minus(dollars)).isInstanceOf(CurrencyMismatchException.class);
		assertThatThrownBy(() -> rupees.isGreaterThan(dollars)).isInstanceOf(CurrencyMismatchException.class);
	}

	@Test
	void reportsACurrencyMismatchAsAnUnprocessableRequest() {
		CurrencyMismatchException mismatch = new CurrencyMismatchException("INR", "AED");

		assertThat(mismatch.status()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
		assertThat(mismatch.code()).isEqualTo("CURRENCY_MISMATCH");
	}

	@Test
	void comparesAmounts() {
		Money estimate = Money.of("85000", "INR");
		Money reserve = Money.of("70000", "INR");

		assertThat(estimate.isGreaterThan(reserve)).isTrue();
		assertThat(reserve.isGreaterThan(estimate)).isFalse();
		assertThat(reserve.isGreaterThan(Money.of("70000.00", "INR"))).isFalse();
	}

	@Test
	void floorsNegativeAmountsAtZero() {
		assertThat(Money.of("-15000", "INR").atLeastZero()).isEqualTo(Money.zero("INR"));
		assertThat(Money.of("15000", "INR").atLeastZero()).isEqualTo(Money.of("15000", "INR"));
	}

	@Test
	void takesAPercentageRoundingHalfUpToThePaisa() {
		assertThat(Money.of("80000", "INR").percent(50)).isEqualTo(Money.of("40000", "INR"));
		assertThat(Money.of("100.01", "INR").percent(50)).isEqualTo(Money.of("50.01", "INR"));
	}

	@Test
	void picksTheSmallerOfTwoAmounts() {
		assertThat(Money.of("35000", "INR").min(Money.of("60000", "INR"))).isEqualTo(Money.of("35000", "INR"));
		assertThat(Money.of("60000", "INR").min(Money.of("35000", "INR"))).isEqualTo(Money.of("35000", "INR"));
		assertThatThrownBy(() -> Money.of("1", "INR").min(Money.of("1", "SGD")))
				.isInstanceOf(CurrencyMismatchException.class);
	}
}
