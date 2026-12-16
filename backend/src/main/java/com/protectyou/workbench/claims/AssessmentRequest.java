package com.protectyou.workbench.claims;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.protectyou.workbench.assessments.AssessmentDraft;
import com.protectyou.workbench.assessments.Liability;
import com.protectyou.workbench.shared.Amounts;
import com.protectyou.workbench.shared.Money;

/**
 * Record an assessment (design.md section 2.5). liabilityPercent is only for PARTIAL.
 * version is the claim version the adjuster was looking at (ADR 0015).
 */
public record AssessmentRequest(
		@NotNull Liability liability,
		@Schema(nullable = true) Integer liabilityPercent,
		@NotBlank @Pattern(regexp = Amounts.PATTERN, message = Amounts.MESSAGE) String approvedAmount,
		@NotBlank @Pattern(regexp = Amounts.PATTERN, message = Amounts.MESSAGE) String reserveAmount,
		@Schema(nullable = true) @Size(max = 1000) String reserveReason,
		@NotNull List<@NotBlank String> acknowledgedWarnings,
		@Schema(nullable = true) @Size(max = 2000) String notes,
		@NotNull Long version) {

	AssessmentDraft toDraft(String currency) {
		return new AssessmentDraft(liability, liabilityPercent,
				new Money(new BigDecimal(approvedAmount), currency), new Money(new BigDecimal(reserveAmount), currency),
				blankToNull(reserveReason), Set.copyOf(acknowledgedWarnings), blankToNull(notes));
	}

	private static String blankToNull(String text) {
		return text == null || text.isBlank() ? null : text.strip();
	}
}
