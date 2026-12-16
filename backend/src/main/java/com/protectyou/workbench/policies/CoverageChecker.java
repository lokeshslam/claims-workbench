package com.protectyou.workbench.policies;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.protectyou.workbench.shared.Money;

/**
 * The coverage warnings from design.md section 2.1. The system warns; the adjuster decides (ADR 0002).
 * Warnings are worked out on every read and never stored.
 */
public final class CoverageChecker {

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

	private CoverageChecker() {
	}

	public static List<Warning> check(CoverageFacts facts) {
		List<Warning> warnings = new ArrayList<>();

		if (facts.policyStatus() != PolicyStatus.ACTIVE) {
			warnings.add(warning("POLICY_NOT_ACTIVE",
					facts.policyStatus() == PolicyStatus.CANCELLED ? "Policy was cancelled" : "Policy has lapsed", null));
		}
		if (facts.incidentDate().isBefore(facts.policyStart()) || facts.incidentDate().isAfter(facts.policyEnd())) {
			warnings.add(warning("INCIDENT_OUTSIDE_POLICY_PERIOD", "Incident on " + DAY.format(facts.incidentDate())
					+ " is outside the policy period " + DAY.format(facts.policyStart()) + " to "
					+ DAY.format(facts.policyEnd()), null));
		}
		if (!facts.coverType().covers(facts.lossType())) {
			warnings.add(warning("LOSS_NOT_COVERED",
					facts.coverType().label() + " cover does not include " + facts.lossType().label(), null));
		}

		Money estimate = facts.latestEstimate();
		if (estimate != null && estimate.isGreaterThan(facts.limit())) {
			warnings.add(warning("ESTIMATE_EXCEEDS_LIMIT", "Latest estimate exceeds the policy limit by",
					estimate.minus(facts.limit())));
		}
		// After approval the reserve is usually net of excess, so comparing it with the gross estimate would be noise.
		if (estimate != null && facts.beforeDecision() && estimate.isGreaterThan(facts.reserve())) {
			warnings.add(warning("ESTIMATE_EXCEEDS_RESERVE", "Latest estimate exceeds the reserve by",
					estimate.minus(facts.reserve())));
		}

		if (facts.excess().isGreaterThan(Money.zero(facts.excess().currency()))) {
			warnings.add(new Warning("EXCESS_APPLIES", Severity.INFO, "Excess applies:", facts.excess()));
		}
		return List.copyOf(warnings);
	}

	private static Warning warning(String code, String message, Money amount) {
		return new Warning(code, Severity.WARNING, message, amount);
	}
}
