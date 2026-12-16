package com.protectyou.workbench.claims;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.protectyou.workbench.shared.Amounts;

/**
 * Move a claim to another stage. version is the claim version the adjuster was looking at (ADR 0015).
 * reason is required for Declined and reopen; payment is required for Settled and refused otherwise.
 */
public record TransitionRequest(
		@NotNull ClaimStatus to,
		@Schema(nullable = true) @Size(max = 1000) String reason,
		@Schema(nullable = true) @Valid PaymentRequest payment,
		@NotNull Long version) {

	public record PaymentRequest(
			@NotBlank @Pattern(regexp = Amounts.PATTERN, message = Amounts.MESSAGE)
			String amount,
			@NotBlank @Size(max = 200) String payee) {
	}
}
