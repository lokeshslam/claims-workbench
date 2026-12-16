package com.protectyou.workbench.shared.error;

import org.springframework.http.HttpStatus;

/** A business rule refused the request (422). The code says which rule; the message explains it to the adjuster. */
public final class RuleViolationException extends ApiException {

	private final String code;

	public RuleViolationException(String code, String message) {
		super(message);
		this.code = code;
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.UNPROCESSABLE_CONTENT;
	}

	@Override
	public String code() {
		return code;
	}
}
