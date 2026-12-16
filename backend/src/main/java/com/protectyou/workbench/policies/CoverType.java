package com.protectyou.workbench.policies;

import java.util.EnumSet;
import java.util.Set;

/** The kind of cover a policy gives, and which losses it includes (design.md section 2.1). */
public enum CoverType {

	COMPREHENSIVE("Comprehensive", EnumSet.of(LossType.OWN_DAMAGE, LossType.THIRD_PARTY, LossType.THEFT)),
	THIRD_PARTY_ONLY("Third-party only", EnumSet.of(LossType.THIRD_PARTY)),
	PROPERTY_STANDARD("Property standard", EnumSet.of(LossType.FIRE, LossType.WATER_DAMAGE));

	private final String label;
	private final Set<LossType> covered;

	CoverType(String label, Set<LossType> covered) {
		this.label = label;
		this.covered = covered;
	}

	public boolean covers(LossType lossType) {
		return covered.contains(lossType);
	}

	public String label() {
		return label;
	}
}
