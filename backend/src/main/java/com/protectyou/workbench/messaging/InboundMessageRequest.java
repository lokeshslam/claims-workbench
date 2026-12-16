package com.protectyou.workbench.messaging;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.protectyou.workbench.shared.Amounts;

/** A message from a repairer's system (design.md section 5). A revised estimate becomes a new repair estimate. */
public record InboundMessageRequest(
		@NotBlank @Size(max = 40) String claimNumber,
		@NotBlank @Size(max = 2000) String body,
		@Schema(nullable = true) @Valid RevisedEstimateRequest revisedEstimate) {

	/** Must be in the claim's currency. */
	public record RevisedEstimateRequest(
			@NotBlank @Pattern(regexp = Amounts.PATTERN, message = Amounts.MESSAGE) String amount,
			@NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter currency code like INR") String currency) {
	}
}
