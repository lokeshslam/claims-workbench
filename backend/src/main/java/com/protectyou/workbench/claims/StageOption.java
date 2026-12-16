package com.protectyou.workbench.claims;

/**
 * A stage the claim could move to next. When blocked, blockedCode is the API error code a move would get
 * and blockedReason explains it to the adjuster; both are null when allowed.
 */
public record StageOption(ClaimStatus to, boolean allowed, String blockedCode, String blockedReason) {

	static StageOption allowed(ClaimStatus to) {
		return new StageOption(to, true, null, null);
	}

	static StageOption blocked(ClaimStatus to, String code, String reason) {
		return new StageOption(to, false, code, reason);
	}
}
