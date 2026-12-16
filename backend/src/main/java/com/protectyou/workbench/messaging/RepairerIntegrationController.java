package com.protectyou.workbench.messaging;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Called by a repairer's system, not by an adjuster, so it takes no X-Adjuster-Id. It has no caller
 * authentication yet (known gap, ADR 0007).
 */
@RestController
@RequestMapping("/api/v1/integrations/repairers/{repairerId}/messages")
class RepairerIntegrationController {

	private final MessageService messages;

	RepairerIntegrationController(MessageService messages) {
		this.messages = messages;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	MessageResponse receiveRepairerMessage(@PathVariable long repairerId,
			@Valid @RequestBody InboundMessageRequest request) {
		return messages.receive(repairerId, request);
	}
}
