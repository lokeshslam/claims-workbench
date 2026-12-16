package com.protectyou.workbench.shared.adjuster;

import org.springframework.http.HttpStatus;

import com.protectyou.workbench.shared.error.ApiException;

public final class UnknownAdjusterException extends ApiException {

	UnknownAdjusterException(String message) {
		super(message);
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.UNAUTHORIZED;
	}

	@Override
	public String code() {
		return "UNKNOWN_ADJUSTER";
	}
}
