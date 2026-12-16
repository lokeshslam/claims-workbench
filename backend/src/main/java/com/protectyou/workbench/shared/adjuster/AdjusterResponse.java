package com.protectyou.workbench.shared.adjuster;

public record AdjusterResponse(long id, String name) {

	static AdjusterResponse from(Adjuster adjuster) {
		return new AdjusterResponse(adjuster.getId(), adjuster.getName());
	}
}
