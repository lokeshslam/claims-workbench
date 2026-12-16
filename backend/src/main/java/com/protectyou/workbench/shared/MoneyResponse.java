package com.protectyou.workbench.shared;

/** Money in API responses. The amount is a string ("70000.00") so it stays exact in JavaScript. */
public record MoneyResponse(String amount, String currency) {

	public static MoneyResponse of(Money money) {
		return new MoneyResponse(money.amount().toPlainString(), money.currency());
	}

	public static MoneyResponse ofNullable(Money money) {
		return money == null ? null : of(money);
	}
}
