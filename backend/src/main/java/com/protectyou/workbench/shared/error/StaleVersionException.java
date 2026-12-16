package com.protectyou.workbench.shared.error;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;

/** The change was based on an older version of the record (ADR 0015). Says who changed it and when. */
public final class StaleVersionException extends ApiException {

	private final long currentVersion;
	private final String changedBy;
	private final Instant changedAt;

	public StaleVersionException(long currentVersion, String changedBy, Instant changedAt) {
		super("This claim was changed since you opened it");
		this.currentVersion = currentVersion;
		this.changedBy = changedBy;
		this.changedAt = changedAt;
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.CONFLICT;
	}

	@Override
	public String code() {
		return "STALE_VERSION";
	}

	@Override
	public Map<String, Object> properties() {
		Map<String, Object> properties = new LinkedHashMap<>();   // allows null: changedBy may be unknown
		properties.put("currentVersion", currentVersion);
		properties.put("changedBy", changedBy);
		properties.put("changedAt", changedAt);
		return properties;
	}
}
