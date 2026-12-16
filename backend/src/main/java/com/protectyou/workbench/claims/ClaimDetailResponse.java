package com.protectyou.workbench.claims;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

import com.protectyou.workbench.policies.CoverType;
import com.protectyou.workbench.policies.LossType;
import com.protectyou.workbench.policies.PolicyStatus;
import com.protectyou.workbench.policies.PolicySummary;
import com.protectyou.workbench.policies.Severity;
import com.protectyou.workbench.policies.Warning;
import com.protectyou.workbench.shared.MoneyResponse;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;
import com.protectyou.workbench.shared.repairer.RepairerResponse;

/** Everything the claim page needs in one response (design.md section 5). */
public record ClaimDetailResponse(
		long id,
		String number,
		ClaimType type,
		ClaimStatus status,
		Market market,
		String currency,
		long version,
		Instant reportedAt,
		AdjusterResponse assignedAdjuster,
		@Schema(nullable = true) RepairerResponse repairer,
		ClaimantResponse claimant,
		IncidentResponse incident,
		PolicyResponse policy,
		MoneySummaryResponse money,
		List<WarningResponse> warnings,
		List<StageOptionResponse> nextStages) {

	public record ClaimantResponse(
			String name,
			@Schema(nullable = true) String phone,
			@Schema(nullable = true) String email) {
	}

	public record IncidentResponse(LocalDate date, String location, LossType lossType, String description) {
	}

	public record PolicyResponse(
			long id,
			String number,
			String holderName,
			@Schema(nullable = true) String vehicleRegistration,
			CoverType coverType,
			LocalDate startDate,
			LocalDate endDate,
			PolicyStatus status,
			MoneyResponse limit,
			MoneyResponse excess) {

		static PolicyResponse from(PolicySummary policy) {
			return new PolicyResponse(policy.id(), policy.number(), policy.holderName(), policy.vehicleRegistration(),
					policy.coverType(), policy.startDate(), policy.endDate(), policy.status(),
					MoneyResponse.of(policy.limit()), MoneyResponse.of(policy.excess()));
		}
	}

	public record MoneySummaryResponse(
			MoneyResponse reserve,
			MoneyResponse paid,
			MoneyResponse outstanding,
			MoneyResponse potential,
			@Schema(nullable = true) MoneyResponse latestEstimate,
			@Schema(nullable = true) MoneyResponse payable) {
	}

	public record WarningResponse(
			String code,
			Severity severity,
			String message,
			@Schema(nullable = true) MoneyResponse amount) {

		static WarningResponse from(Warning warning) {
			return new WarningResponse(warning.code(), warning.severity(), warning.message(),
					MoneyResponse.ofNullable(warning.amount()));
		}
	}

	public record StageOptionResponse(ClaimStatus to, boolean allowed, @Schema(nullable = true) String blockedReason) {

		static StageOptionResponse from(StageOption option) {
			return new StageOptionResponse(option.to(), option.allowed(), option.blockedReason());
		}
	}
}
