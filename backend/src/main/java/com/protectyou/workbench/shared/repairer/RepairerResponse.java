package com.protectyou.workbench.shared.repairer;

public record RepairerResponse(long id, String name, String city) {

	public static RepairerResponse from(Repairer repairer) {
		return new RepairerResponse(repairer.getId(), repairer.getName(), repairer.getCity());
	}
}
