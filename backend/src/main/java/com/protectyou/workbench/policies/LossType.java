package com.protectyou.workbench.policies;

/** What kind of loss a claim is for. Which losses a policy covers depends on its CoverType. */
public enum LossType {

	OWN_DAMAGE("own damage"),
	THIRD_PARTY("third-party liability"),
	THEFT("theft"),
	FIRE("fire"),
	WATER_DAMAGE("water damage");

	private final String label;

	LossType(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
