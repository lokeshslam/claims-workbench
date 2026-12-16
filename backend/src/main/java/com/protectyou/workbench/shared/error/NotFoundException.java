package com.protectyou.workbench.shared.error;

import org.springframework.http.HttpStatus;

public final class NotFoundException extends ApiException {

	public NotFoundException(String thing, long id) {
		super("No " + thing + " with id " + id);
	}

	/** For lookups by something other than an id, for example a claim number. */
	public NotFoundException(String detail) {
		super(detail);
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.NOT_FOUND;
	}

	@Override
	public String code() {
		return "NOT_FOUND";
	}
}
