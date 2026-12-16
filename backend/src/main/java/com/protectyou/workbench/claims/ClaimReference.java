package com.protectyou.workbench.claims;

/** What other modules need to know about a claim. repairerId is null when no repairer is assigned. */
public record ClaimReference(long id, String number, Long repairerId, String currency) {
}
