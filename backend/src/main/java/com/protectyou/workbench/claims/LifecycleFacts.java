package com.protectyou.workbench.claims;

/** The facts the stage rules depend on, gathered from other modules by the caller. */
public record LifecycleFacts(boolean hasApprovingAssessment, boolean reserveAboveZero, boolean hasOutstanding) {
}
