package com.protectyou.workbench.shared.error;

import java.util.Map;

import org.springframework.http.HttpStatus;

/**
 * A business rule refused the request (422). The code says which rule; the message explains it to the adjuster;
 * properties carry details the UI can use, for example which warnings are still unacknowledged.
 */
public final class RuleViolationException extends ApiException {

	private final String code;
	private final Map<String, Object> properties;

	public RuleViolationException(String code, String message) {
		this(code, message, Map.of());
	}

	public RuleViolationException(String code, String message, Map<String, Object> properties) {
		super(message);
		this.code = code;
		this.properties = Map.copyOf(properties);
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.UNPROCESSABLE_CONTENT;
	}

	@Override
	public String code() {
		return code;
	}

	@Override
	public Map<String, Object> properties() {
		return properties;
	}
}
