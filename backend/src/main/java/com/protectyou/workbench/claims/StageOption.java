package com.protectyou.workbench.claims;

/** A stage the claim could move to next. blockedReason explains why it can't yet, and is null when allowed. */
public record StageOption(ClaimStatus to, boolean allowed, String blockedReason) {

	static StageOption allowed(ClaimStatus to) {
		return new StageOption(to, true, null);
	}

	static StageOption blocked(ClaimStatus to, String reason) {
		return new StageOption(to, false, reason);
	}
}
