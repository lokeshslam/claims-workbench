package com.protectyou.workbench.shared.error;

import java.util.Map;

import org.springframework.http.HttpStatus;

/**
 * An error the API reports to its caller. ApiExceptionHandler turns it into RFC 9457 problem details
 * with this exception's status, its message as "detail", and a machine-readable "code".
 */
public abstract class ApiException extends RuntimeException {

	protected ApiException(String message) {
		super(message);
	}

	public abstract HttpStatus status();

	/** Stable identifier the frontend switches on, for example STALE_VERSION. */
	public abstract String code();

	/** Extra fields for the problem body, for example the current version on a conflict. */
	public Map<String, Object> properties() {
		return Map.of();
	}
}
