package com.protectyou.workbench.shared.error;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;

/** Invalid input found by code rather than by annotations. Same body shape as bean-validation errors. */
public final class ValidationFailedException extends ApiException {

	private final String field;
	private final String fieldMessage;

	public ValidationFailedException(String field, String fieldMessage) {
		super("The request has invalid fields");
		this.field = field;
		this.fieldMessage = fieldMessage;
	}

	/** The invalid field, for example "payment.amount". */
	public String field() {
		return field;
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.BAD_REQUEST;
	}

	@Override
	public String code() {
		return "VALIDATION_FAILED";
	}

	@Override
	public Map<String, Object> properties() {
		return Map.of("errors", List.of(Map.of("field", field, "message", fieldMessage)));
	}
}
