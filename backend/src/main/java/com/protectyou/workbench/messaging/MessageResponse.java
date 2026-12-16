package com.protectyou.workbench.messaging;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

import com.protectyou.workbench.shared.adjuster.Adjuster;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;
import com.protectyou.workbench.shared.repairer.Repairer;
import com.protectyou.workbench.shared.repairer.RepairerResponse;

/** One message in the thread. sentBy is the adjuster for outbound messages and null for replies. */
public record MessageResponse(
		long id,
		MessageDirection direction,
		String body,
		DeliveryStatus status,
		int attempts,
		@Schema(nullable = true) String lastError,
		@Schema(nullable = true) AdjusterResponse sentBy,
		RepairerResponse repairer,
		Instant createdAt,
		@Schema(nullable = true) Instant deliveredAt) {

	static MessageResponse from(RepairerMessage message, Adjuster sender, Repairer repairer) {
		return new MessageResponse(message.getId(), message.getDirection(), message.getBody(), message.getStatus(),
				message.getAttempts(), message.getLastError(),
				sender == null ? null : new AdjusterResponse(sender.getId(), sender.getName()),
				RepairerResponse.from(repairer), message.getCreatedAt(), message.getDeliveredAt());
	}
}
