package com.protectyou.workbench.shared;

/** The format for amounts sent to the API: up to 12 digits and 2 decimals, as a string ("1500" or "1500.50"). */
public final class Amounts {

	public static final String PATTERN = "\\d{1,12}(\\.\\d{1,2})?";

	public static final String MESSAGE = "must be an amount like 1500 or 1500.50";

	private Amounts() {
	}
}
