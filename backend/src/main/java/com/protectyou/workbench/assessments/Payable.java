package com.protectyou.workbench.assessments;

import com.protectyou.workbench.shared.Money;

/**
 * What to pay on settlement (design.md section 2.5): approved amount × liability % − excess,
 * never below zero and never more than outstanding.
 */
public final class Payable {

	private Payable() {
	}

	public static Money of(Money approved, int liabilityPercent, Money excess, Money outstanding) {
		return approved.percent(liabilityPercent).minus(excess).atLeastZero().min(outstanding);
	}
}
