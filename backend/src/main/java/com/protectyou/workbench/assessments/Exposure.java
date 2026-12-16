package com.protectyou.workbench.assessments;

import com.protectyou.workbench.shared.Money;

/**
 * How much money a claim still represents (ADR 0003).
 * Outstanding = reserve - paid. Potential = limit - excess - paid, the worst case under the policy.
 * Neither goes below zero, and both are zero once the claim is Declined or Closed.
 */
public record Exposure(Money reserve, Money paid, Money outstanding, Money potential) {

	public static Exposure of(Money reserve, Money paid, Money limit, Money excess, boolean declinedOrClosed) {
		if (declinedOrClosed) {
			Money zero = Money.zero(reserve.currency());
			return new Exposure(reserve, paid, zero, zero);
		}
		Money outstanding = reserve.minus(paid).atLeastZero();
		Money potential = limit.minus(excess).minus(paid).atLeastZero();
		return new Exposure(reserve, paid, outstanding, potential);
	}
}
