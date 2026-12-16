package com.protectyou.workbench.shared.adjuster;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The "Working as" picker's list. Needs no X-Adjuster-Id, because it is how one gets chosen. */
@RestController
@RequestMapping("/api/v1/adjusters")
class AdjusterController {

	private final AdjusterRepository adjusters;

	AdjusterController(AdjusterRepository adjusters) {
		this.adjusters = adjusters;
	}

	/** Method names become the contract's operationIds, so each one is unique across the API. */
	@GetMapping
	List<AdjusterResponse> listAdjusters() {
		return adjusters.findAllByOrderByNameAsc().stream().map(AdjusterResponse::from).toList();
	}
}
