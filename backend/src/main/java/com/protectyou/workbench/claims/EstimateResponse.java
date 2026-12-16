package com.protectyou.workbench.claims;

import java.time.Instant;

import com.protectyou.workbench.shared.MoneyResponse;
import com.protectyou.workbench.shared.repairer.RepairerResponse;

public record EstimateResponse(
		long id,
		MoneyResponse amount,
		String description,
		Instant receivedAt,
		RepairerResponse repairer) {
}
