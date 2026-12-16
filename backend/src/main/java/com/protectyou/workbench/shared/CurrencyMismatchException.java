package com.protectyou.workbench.shared;

import org.springframework.http.HttpStatus;

import com.protectyou.workbench.shared.error.ApiException;

/** Amounts in different currencies were combined. Adding rupees to dirhams gives a total that looks right and is wrong. */
public final class CurrencyMismatchException extends ApiException {

	public CurrencyMismatchException(String currency, String otherCurrency) {
		super("Cannot combine " + currency + " with " + otherCurrency);
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.UNPROCESSABLE_CONTENT;
	}

	@Override
	public String code() {
		return "CURRENCY_MISMATCH";
	}
}
