package com.protectyou.workbench.messaging;

import java.util.List;

import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;
import com.protectyou.workbench.shared.error.ValidationFailedException;

/** The adjuster's side of repairer messaging (design.md section 5). */
@RestController
@RequestMapping("/api/v1")
class MessageController {

	private final MessageService messages;

	MessageController(MessageService messages) {
		this.messages = messages;
	}

	@GetMapping("/claims/{claimId}/messages")
	List<MessageResponse> listMessages(@PathVariable long claimId, CurrentAdjuster adjuster) {
		return messages.thread(claimId);
	}

	/**
	 * 202: the message is queued, and delivery happens in the background (ADR 0007). The header is checked here
	 * rather than by Spring, so a missing key gets the same VALIDATION_FAILED body as any other invalid field.
	 */
	@PostMapping("/claims/{claimId}/messages")
	@ResponseStatus(HttpStatus.ACCEPTED)
	MessageResponse sendMessage(@PathVariable long claimId, CurrentAdjuster adjuster,
			@Parameter(required = true, description = "One key per message draft. "
					+ "Sending the same draft again with the same key returns the original message.")
			@RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
			@Valid @RequestBody MessageRequest request) {
		if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 100) {
			throw new ValidationFailedException("Idempotency-Key",
					"Required, up to 100 characters: one key per message draft");
		}
		return messages.send(claimId, request.body().strip(), idempotencyKey, adjuster);
	}

	@PostMapping("/messages/{messageId}/retry")
	@ResponseStatus(HttpStatus.ACCEPTED)
	MessageResponse retryMessage(@PathVariable long messageId, CurrentAdjuster adjuster) {
		return messages.retry(messageId);
	}
}
