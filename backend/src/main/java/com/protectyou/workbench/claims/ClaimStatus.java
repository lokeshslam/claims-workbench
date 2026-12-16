package com.protectyou.workbench.claims;

/** Claim stages (design.md section 2.4, ADR 0005). */
public enum ClaimStatus {

	OPEN, UNDER_REVIEW, AWAITING_INFO, APPROVED, DECLINED, SETTLED, CLOSED;

	/** Still being worked out: no approve or decline decision yet. */
	public boolean isBeforeDecision() {
		return this == OPEN || this == UNDER_REVIEW || this == AWAITING_INFO;
	}

	/** Reserve released; outstanding and potential are zero. */
	public boolean isDeclinedOrClosed() {
		return this == DECLINED || this == CLOSED;
	}

	/** Assessments are recorded while the claim is being worked out (design.md section 2.5). */
	public boolean allowsAssessment() {
		return this == UNDER_REVIEW || this == AWAITING_INFO;
	}
}
