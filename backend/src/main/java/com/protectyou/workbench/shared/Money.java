package com.protectyou.workbench.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * An exact amount in one currency. Always two decimal places, so equals() compares values.
 * Never rounds silently, and refuses to combine different currencies.
 */
public record Money(BigDecimal amount, String currency) {

	private static final Pattern CURRENCY_CODE = Pattern.compile("[A-Z]{3}");

	public Money {
		Objects.requireNonNull(amount, "amount");
		Objects.requireNonNull(currency, "currency");
		if (!CURRENCY_CODE.matcher(currency).matches()) {
			throw new IllegalArgumentException("Currency must be a 3-letter ISO 4217 code, got: " + currency);
		}
		try {
			amount = amount.setScale(2, RoundingMode.UNNECESSARY);
		}
		catch (ArithmeticException tooPrecise) {
			throw new IllegalArgumentException("Amount has more than 2 decimal places: " + amount);
		}
	}

	public static Money of(String amount, String currency) {
		return new Money(new BigDecimal(amount), currency);
	}

	public static Money zero(String currency) {
		return new Money(BigDecimal.ZERO, currency);
	}

	public Money plus(Money other) {
		requireSameCurrency(other);
		return new Money(amount.add(other.amount), currency);
	}

	public Money minus(Money other) {
		requireSameCurrency(other);
		return new Money(amount.subtract(other.amount), currency);
	}

	public boolean isGreaterThan(Money other) {
		requireSameCurrency(other);
		return amount.compareTo(other.amount) > 0;
	}

	public Money atLeastZero() {
		return amount.signum() < 0 ? zero(currency) : this;
	}

	/** This amount × percent / 100, rounded half-up to two places. The only place Money rounds, and it says so. */
	public Money percent(int percent) {
		return new Money(amount.multiply(BigDecimal.valueOf(percent)).divide(BigDecimal.valueOf(100), 2,
				RoundingMode.HALF_UP), currency);
	}

	public Money min(Money other) {
		requireSameCurrency(other);
		return amount.compareTo(other.amount) <= 0 ? this : other;
	}

	private void requireSameCurrency(Money other) {
		if (!currency.equals(other.currency)) {
			throw new CurrencyMismatchException(currency, other.currency);
		}
	}
}
