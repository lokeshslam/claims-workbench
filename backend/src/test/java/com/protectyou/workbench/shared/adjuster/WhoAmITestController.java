package com.protectyou.workbench.shared.adjuster;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Test-only endpoint: echoes the adjuster resolved from X-Adjuster-Id. */
@RestController
class WhoAmITestController {

	@GetMapping("/api/v1/test/whoami")
	CurrentAdjuster whoAmI(CurrentAdjuster adjuster) {
		return adjuster;
	}
}
