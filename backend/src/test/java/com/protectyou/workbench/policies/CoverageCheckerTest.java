package com.protectyou.workbench.policies;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.protectyou.workbench.shared.Money;

import static org.assertj.core.api.Assertions.assertThat;

class CoverageCheckerTest {

	@Test
	void raisesNothingForACleanClaim() {
		assertThat(CoverageChecker.check(facts().build())).isEmpty();
	}

	@Test
	void warnsWhenThePolicyIsNotActive() {
		assertThat(CoverageChecker.check(facts().policyStatus(PolicyStatus.CANCELLED).build()))
				.singleElement()
				.satisfies(warning -> {
					assertThat(warning.code()).isEqualTo("POLICY_NOT_ACTIVE");
					assertThat(warning.severity()).isEqualTo(Severity.WARNING);
					assertThat(warning.message()).isEqualTo("Policy was cancelled");
				});
		assertThat(messages(facts().policyStatus(PolicyStatus.LAPSED).build())).containsExactly("Policy has lapsed");
	}

	@Test
	void treatsTheFirstAndLastDayOfThePolicyAsCovered() {
		assertThat(codes(facts().incidentDate("2026-04-01").build())).isEmpty();
		assertThat(codes(facts().incidentDate("2027-03-31").build())).isEmpty();
	}

	@Test
	void warnsWhenTheIncidentIsOutsideThePolicyPeriod() {
		assertThat(messages(facts().incidentDate("2026-03-31").build()))
				.containsExactly("Incident on 31 Mar 2026 is outside the policy period 01 Apr 2026 to 31 Mar 2027");
		assertThat(codes(facts().incidentDate("2027-04-01").build())).containsExactly("INCIDENT_OUTSIDE_POLICY_PERIOD");
	}

	@Test
	void warnsWhenTheCoverDoesNotIncludeTheLoss() {
		assertThat(messages(facts().coverType(CoverType.THIRD_PARTY_ONLY).lossType(LossType.OWN_DAMAGE).build()))
				.containsExactly("Third-party only cover does not include own damage");
		assertThat(codes(facts().coverType(CoverType.THIRD_PARTY_ONLY).lossType(LossType.THIRD_PARTY).build())).isEmpty();
		assertThat(codes(facts().coverType(CoverType.COMPREHENSIVE).lossType(LossType.THEFT).build())).isEmpty();
	}

	@Test
	void warnsWhenTheLatestEstimateExceedsTheLimit() {
		List<Warning> warnings = CoverageChecker.check(
				facts().limit("150000").reserve("200000").latestEstimate("180000").build());

		assertThat(warnings).singleElement().satisfies(warning -> {
			assertThat(warning.code()).isEqualTo("ESTIMATE_EXCEEDS_LIMIT");
			assertThat(warning.message()).isEqualTo("Latest estimate exceeds the policy limit by");
			assertThat(warning.amount()).isEqualTo(Money.of("30000", "INR"));
		});
	}

	@Test
	void raisesNoLimitWarningWhenTheEstimateEqualsTheLimit() {
		assertThat(codes(facts().limit("150000").reserve("150000").latestEstimate("150000").build())).isEmpty();
	}

	@Test
	void warnsWhenTheLatestEstimateExceedsTheReserveBeforeADecision() {
		List<Warning> warnings = CoverageChecker.check(facts().reserve("70000").latestEstimate("85000").build());

		assertThat(warnings).singleElement().satisfies(warning -> {
			assertThat(warning.code()).isEqualTo("ESTIMATE_EXCEEDS_RESERVE");
			assertThat(warning.message()).isEqualTo("Latest estimate exceeds the reserve by");
			assertThat(warning.amount()).isEqualTo(Money.of("15000", "INR"));
		});
	}

	@Test
	void ignoresTheEstimateGapOnceTheClaimIsDecided() {
		assertThat(codes(facts().reserve("70000").latestEstimate("85000").decided().build())).isEmpty();
	}

	@Test
	void notesAnExcessAsInformation() {
		assertThat(CoverageChecker.check(facts().excess("5000").build())).singleElement().satisfies(warning -> {
			assertThat(warning.code()).isEqualTo("EXCESS_APPLIES");
			assertThat(warning.severity()).isEqualTo(Severity.INFO);
			assertThat(warning.message()).isEqualTo("Excess applies:");
			assertThat(warning.amount()).isEqualTo(Money.of("5000", "INR"));
		});
	}

	@Test
	void raisesTheDemoClaimsWarningsInOrder() {
		CoverageFacts demoClaim = facts().excess("5000").reserve("70000").latestEstimate("85000").build();

		assertThat(codes(demoClaim)).containsExactly("ESTIMATE_EXCEEDS_RESERVE", "EXCESS_APPLIES");
	}

	private static List<String> codes(CoverageFacts facts) {
		return CoverageChecker.check(facts).stream().map(Warning::code).toList();
	}

	private static List<String> messages(CoverageFacts facts) {
		return CoverageChecker.check(facts).stream().map(Warning::message).toList();
	}

	private static FactsBuilder facts() {
		return new FactsBuilder();
	}

	/** Defaults describe a claim with no problems: active comprehensive policy, own damage inside the period, no excess, no estimate. */
	private static final class FactsBuilder {

		private PolicyStatus policyStatus = PolicyStatus.ACTIVE;
		private CoverType coverType = CoverType.COMPREHENSIVE;
		private LossType lossType = LossType.OWN_DAMAGE;
		private LocalDate incidentDate = LocalDate.parse("2026-12-02");
		private String limit = "500000";
		private String excess = "0";
		private String reserve = "70000";
		private String latestEstimate;
		private boolean beforeDecision = true;

		FactsBuilder policyStatus(PolicyStatus value) {
			policyStatus = value;
			return this;
		}

		FactsBuilder coverType(CoverType value) {
			coverType = value;
			return this;
		}

		FactsBuilder lossType(LossType value) {
			lossType = value;
			return this;
		}

		FactsBuilder incidentDate(String value) {
			incidentDate = LocalDate.parse(value);
			return this;
		}

		FactsBuilder limit(String value) {
			limit = value;
			return this;
		}

		FactsBuilder excess(String value) {
			excess = value;
			return this;
		}

		FactsBuilder reserve(String value) {
			reserve = value;
			return this;
		}

		FactsBuilder latestEstimate(String value) {
			latestEstimate = value;
			return this;
		}

		FactsBuilder decided() {
			beforeDecision = false;
			return this;
		}

		CoverageFacts build() {
			return new CoverageFacts(policyStatus, LocalDate.parse("2026-04-01"), LocalDate.parse("2027-03-31"),
					coverType, inr(limit), inr(excess), incidentDate, lossType,
					latestEstimate == null ? null : inr(latestEstimate), inr(reserve), beforeDecision);
		}

		private static Money inr(String amount) {
			return Money.of(amount, "INR");
		}
	}
}
