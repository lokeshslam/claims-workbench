# Slice 3: Claim Page (Read-Only) — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Open a claim and see everything the workflow needs before acting: incident, policy and coverage, repair estimates, money, warnings, and which stages it can move to next (with reasons for blocked ones).

**Architecture:**
- **Three pure rule sets, each unit-tested:**
  - `CoverageChecker` (policies): the six warnings.
  - `Exposure` (assessments): outstanding and potential.
  - `ClaimLifecycle` (claims): next stages and blocked reasons.
- **One read service:** `ClaimQueryService` in the claims module builds the claim detail. It calls the other modules only through their public services (`PolicyService`, `AssessmentService`). Modules refer to each other's rows by id, never through JPA associations.
- **The contract:** springdoc generates it, a customizer shapes it (every field required; nullable fields explicit; `X-Adjuster-Id` documented as a header), a drift test checks it against `contract/openapi.json`, and `openapi-typescript` turns it into frontend types.
- **The frontend:** gains React Router, `en-IN` formatting and the claim page. The claim's panels come from one request; repair estimates load separately with their own error state.

**Tech stack:** as before, plus springdoc-openapi 3.3.0 (built against Spring Boot 4.2.0), openapi-typescript 7, and React Router 8.

## Global constraints

- **Contract versions:** springdoc output is OpenAPI 3.1, and `contract/openapi.json` is generated, never hand-edited.
- **Money in JSON:** `{ "amount": "70000.00", "currency": "INR" }`, with the amount as a string.
- **Warnings:** sent as `{code, severity, message, amount}`. When `amount` is present, the UI shows `message` followed by the formatted amount.
- **Formatting:** all amounts and dates are formatted in the UI with `en-IN`. Java has no Indian digit grouping without extra libraries, which is one reason amounts travel as data, not text.
- **Header:** every endpoint except `GET /adjusters` requires `X-Adjuster-Id`.
- **Way of working:** the developer reviews each task, writes a journal entry, and says whether to commit.

## Decisions made in this plan (confirm or change before Task 1)

1. **The "estimate exceeds reserve" warning only shows before a decision** (Open, Under review, Awaiting info). After approval, the reserve is usually set net of excess, so the gross estimate would always "exceed" it. That would be noise on every settled claim.
2. **Amounts are strings in JSON** (`"70000.00"`), because JavaScript numbers are floating point.
3. **A blocked action's reason is shown as visible text under the buttons,** not in a hover tooltip. Nobody has to hunt for it, and it works on touch screens and with screen readers.
4. **Contract conventions:**
   - Every response field is required. Fields that can be empty are marked `@Schema(nullable = true)` and become `X | null` in TypeScript.
   - `X-Adjuster-Id` appears as a required header on every operation that needs it.
   - Swagger UI is available at `http://localhost:8080/swagger-ui.html` for the walkthrough.
5. **Modules refer to each other by id and talk through public services.** The claim holds `policyId`, not a `Policy` object, and repositories are package-private, so the compiler enforces the boundaries.
6. **Until the caseload exists (slice 6), `/` is a placeholder** that links to the demo claim.
7. **The stage buttons appear in this slice but do nothing until slice 4.**
8. **The frontend never retries a 4xx error,** because it will fail the same way again. Server errors and network failures are retried twice.

---

### Task 1: Coverage warnings

**Files:**
- Create: `backend/src/main/java/com/protectyou/workbench/policies/LossType.java`
- Create: `backend/src/main/java/com/protectyou/workbench/policies/CoverType.java`
- Create: `backend/src/main/java/com/protectyou/workbench/policies/PolicyStatus.java`
- Create: `backend/src/main/java/com/protectyou/workbench/policies/Severity.java`
- Create: `backend/src/main/java/com/protectyou/workbench/policies/Warning.java`
- Create: `backend/src/main/java/com/protectyou/workbench/policies/CoverageFacts.java`
- Create: `backend/src/main/java/com/protectyou/workbench/policies/CoverageChecker.java`
- Test: `backend/src/test/java/com/protectyou/workbench/policies/CoverageCheckerTest.java`

**Interfaces:**
- **Produces:**
  - `enum LossType { OWN_DAMAGE, THIRD_PARTY, THEFT, FIRE, WATER_DAMAGE }`, with `label()`.
  - `enum CoverType { COMPREHENSIVE, THIRD_PARTY_ONLY, PROPERTY_STANDARD }`, with `covers(LossType)` and `label()`.
  - `enum PolicyStatus { ACTIVE, CANCELLED, LAPSED }`.
  - `enum Severity { WARNING, INFO }`.
  - `record Warning(String code, Severity severity, String message, Money amount)`, where `amount` is nullable.
  - `record CoverageFacts(PolicyStatus policyStatus, LocalDate policyStart, LocalDate policyEnd, CoverType coverType, Money limit, Money excess, LocalDate incidentDate, LossType lossType, Money latestEstimate, Money reserve, boolean beforeDecision)`, where `latestEstimate` is nullable.
  - `static List<Warning> CoverageChecker.check(CoverageFacts)`.

- [ ] **Step 1: Write the failing tests**

Create `backend/src/test/java/com/protectyou/workbench/policies/CoverageCheckerTest.java`:

```java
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
```

- [ ] **Step 2: Run them and confirm they fail**

Run: `cd backend && ./mvnw -q test -Dtest=CoverageCheckerTest`

Expected: FAIL. The build reports `cannot find symbol` for `CoverageChecker`, `CoverageFacts` and the enums.

- [ ] **Step 3: Write the enums and records**

Create `backend/src/main/java/com/protectyou/workbench/policies/LossType.java`:

```java
package com.protectyou.workbench.policies;

/** What kind of loss a claim is for. Which losses a policy covers depends on its CoverType. */
public enum LossType {

	OWN_DAMAGE("own damage"),
	THIRD_PARTY("third-party liability"),
	THEFT("theft"),
	FIRE("fire"),
	WATER_DAMAGE("water damage");

	private final String label;

	LossType(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/policies/CoverType.java`:

```java
package com.protectyou.workbench.policies;

import java.util.EnumSet;
import java.util.Set;

/** The kind of cover a policy gives, and which losses it includes (design.md section 2.1). */
public enum CoverType {

	COMPREHENSIVE("Comprehensive", EnumSet.of(LossType.OWN_DAMAGE, LossType.THIRD_PARTY, LossType.THEFT)),
	THIRD_PARTY_ONLY("Third-party only", EnumSet.of(LossType.THIRD_PARTY)),
	PROPERTY_STANDARD("Property standard", EnumSet.of(LossType.FIRE, LossType.WATER_DAMAGE));

	private final String label;
	private final Set<LossType> covered;

	CoverType(String label, Set<LossType> covered) {
		this.label = label;
		this.covered = covered;
	}

	public boolean covers(LossType lossType) {
		return covered.contains(lossType);
	}

	public String label() {
		return label;
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/policies/PolicyStatus.java`:

```java
package com.protectyou.workbench.policies;

public enum PolicyStatus {
	ACTIVE, CANCELLED, LAPSED
}
```

Create `backend/src/main/java/com/protectyou/workbench/policies/Severity.java`:

```java
package com.protectyou.workbench.policies;

/** WARNING items must be acknowledged in an assessment (slice 5); INFO items need not be. */
public enum Severity {
	WARNING, INFO
}
```

Create `backend/src/main/java/com/protectyou/workbench/policies/Warning.java`:

```java
package com.protectyou.workbench.policies;

import com.protectyou.workbench.shared.Money;

/**
 * Something the adjuster should see before deciding. When amount is not null, the UI shows the message
 * followed by the formatted amount, for example "Latest estimate exceeds the reserve by ₹15,000".
 */
public record Warning(String code, Severity severity, String message, Money amount) {
}
```

Create `backend/src/main/java/com/protectyou/workbench/policies/CoverageFacts.java`:

```java
package com.protectyou.workbench.policies;

import java.time.LocalDate;

import com.protectyou.workbench.shared.Money;

/**
 * Everything the coverage rules look at. latestEstimate is null before any estimate arrives.
 * beforeDecision is true while the claim is Open, Under review or Awaiting info.
 */
public record CoverageFacts(
		PolicyStatus policyStatus,
		LocalDate policyStart,
		LocalDate policyEnd,
		CoverType coverType,
		Money limit,
		Money excess,
		LocalDate incidentDate,
		LossType lossType,
		Money latestEstimate,
		Money reserve,
		boolean beforeDecision) {
}
```

- [ ] **Step 4: Write the checker**

Create `backend/src/main/java/com/protectyou/workbench/policies/CoverageChecker.java`:

```java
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
```

- [ ] **Step 5: Run the tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest=CoverageCheckerTest`

Expected: `Tests run: 11, Failures: 0, Errors: 0`.

- [ ] **Step 6: Review, journal, commit**

```bash
git add backend
git commit -m "Add coverage warning rules"
```

---

### Task 2: Liability exposure

**Files:**
- Create: `backend/src/main/java/com/protectyou/workbench/assessments/Exposure.java`
- Test: `backend/src/test/java/com/protectyou/workbench/assessments/ExposureTest.java`

**Interfaces:**
- **Produces:** `record Exposure(Money reserve, Money paid, Money outstanding, Money potential)` and `static Exposure Exposure.of(Money reserve, Money paid, Money limit, Money excess, boolean declinedOrClosed)`.

- [ ] **Step 1: Write the failing tests**

Create `backend/src/test/java/com/protectyou/workbench/assessments/ExposureTest.java`:

```java
package com.protectyou.workbench.assessments;

import org.junit.jupiter.api.Test;

import com.protectyou.workbench.shared.CurrencyMismatchException;
import com.protectyou.workbench.shared.Money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExposureTest {

	@Test
	void outstandingIsTheReserveLessWhatHasBeenPaid() {
		Exposure exposure = Exposure.of(inr("70000"), inr("0"), inr("500000"), inr("5000"), false);

		assertThat(exposure.outstanding()).isEqualTo(inr("70000"));
	}

	@Test
	void potentialIsTheLimitLessExcessAndPayments() {
		Exposure exposure = Exposure.of(inr("70000"), inr("0"), inr("500000"), inr("5000"), false);

		assertThat(exposure.potential()).isEqualTo(inr("495000"));
	}

	@Test
	void accountsForPaymentsAlreadyMade() {
		Exposure exposure = Exposure.of(inr("45000"), inr("42500"), inr("400000"), inr("2500"), false);

		assertThat(exposure.outstanding()).isEqualTo(inr("2500"));
		assertThat(exposure.potential()).isEqualTo(inr("355000"));
	}

	@Test
	void neverGoesBelowZero() {
		Exposure exposure = Exposure.of(inr("100"), inr("150"), inr("2000"), inr("2500"), false);

		assertThat(exposure.outstanding()).isEqualTo(Money.zero("INR"));
		assertThat(exposure.potential()).isEqualTo(Money.zero("INR"));
	}

	@Test
	void showsNoExposureOnceDeclinedOrClosed() {
		Exposure exposure = Exposure.of(inr("18000"), inr("18000"), inr("350000"), inr("2000"), true);

		assertThat(exposure.reserve()).isEqualTo(inr("18000"));
		assertThat(exposure.paid()).isEqualTo(inr("18000"));
		assertThat(exposure.outstanding()).isEqualTo(Money.zero("INR"));
		assertThat(exposure.potential()).isEqualTo(Money.zero("INR"));
	}

	@Test
	void refusesToMixCurrencies() {
		assertThatThrownBy(() -> Exposure.of(inr("100"), inr("0"), Money.of("20000", "SGD"), Money.of("500", "SGD"), false))
				.isInstanceOf(CurrencyMismatchException.class);
	}

	private static Money inr(String amount) {
		return Money.of(amount, "INR");
	}
}
```

- [ ] **Step 2: Run them and confirm they fail**

Run: `cd backend && ./mvnw -q test -Dtest=ExposureTest`

Expected: FAIL with `cannot find symbol: class Exposure`.

- [ ] **Step 3: Write `Exposure`**

Create `backend/src/main/java/com/protectyou/workbench/assessments/Exposure.java`:

```java
package com.protectyou.workbench.assessments;

import com.protectyou.workbench.shared.Money;

/**
 * How much money a claim still represents (ADR 0003).
 * Outstanding = reserve - paid. Potential = limit - excess - paid, the worst case under the policy.
 * Neither goes below zero, and both are zero once the claim is Declined or Closed.
 */
public record Exposure(Money reserve, Money paid, Money outstanding, Money potential) {

	public static Exposure of(Money reserve, Money paid, Money limit, Money excess, boolean declinedOrClosed) {
		if (declinedOrClosed) {
			Money zero = Money.zero(reserve.currency());
			return new Exposure(reserve, paid, zero, zero);
		}
		Money outstanding = reserve.minus(paid).atLeastZero();
		Money potential = limit.minus(excess).minus(paid).atLeastZero();
		return new Exposure(reserve, paid, outstanding, potential);
	}
}
```

- [ ] **Step 4: Run the tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest=ExposureTest`

Expected: `Tests run: 6, Failures: 0, Errors: 0`.

- [ ] **Step 5: Review, journal, commit**

```bash
git add backend
git commit -m "Add liability exposure calculation"
```

---

### Task 3: Claim lifecycle rules

**Files:**
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimStatus.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/LifecycleFacts.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/StageOption.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimLifecycle.java`
- Test: `backend/src/test/java/com/protectyou/workbench/claims/ClaimLifecycleTest.java`

**Interfaces:**
- **Produces:**
  - `enum ClaimStatus { OPEN, UNDER_REVIEW, AWAITING_INFO, APPROVED, DECLINED, SETTLED, CLOSED }`, with `isBeforeDecision()` and `isDeclinedOrClosed()`.
  - `record LifecycleFacts(boolean hasApprovingAssessment, boolean reserveAboveZero, boolean hasOutstanding)`.
  - `record StageOption(ClaimStatus to, boolean allowed, String blockedReason)`, where `blockedReason` is null when allowed.
  - `static List<StageOption> ClaimLifecycle.options(ClaimStatus from, LifecycleFacts facts)`.

- [ ] **Step 1: Write the failing tests**

Create `backend/src/test/java/com/protectyou/workbench/claims/ClaimLifecycleTest.java`:

```java
package com.protectyou.workbench.claims;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static com.protectyou.workbench.claims.ClaimStatus.APPROVED;
import static com.protectyou.workbench.claims.ClaimStatus.AWAITING_INFO;
import static com.protectyou.workbench.claims.ClaimStatus.CLOSED;
import static com.protectyou.workbench.claims.ClaimStatus.DECLINED;
import static com.protectyou.workbench.claims.ClaimStatus.OPEN;
import static com.protectyou.workbench.claims.ClaimStatus.SETTLED;
import static com.protectyou.workbench.claims.ClaimStatus.UNDER_REVIEW;
import static org.assertj.core.api.Assertions.assertThat;

class ClaimLifecycleTest {

	private static final LifecycleFacts ALL_MET = new LifecycleFacts(true, true, true);
	private static final LifecycleFacts NONE_MET = new LifecycleFacts(false, false, false);

	@Test
	void offersTheNextStagesFromTheDesign() {
		Map<ClaimStatus, List<ClaimStatus>> expected = Map.of(
				OPEN, List.of(UNDER_REVIEW),
				UNDER_REVIEW, List.of(AWAITING_INFO, APPROVED, DECLINED),
				AWAITING_INFO, List.of(UNDER_REVIEW),
				APPROVED, List.of(SETTLED),
				DECLINED, List.of(CLOSED),
				SETTLED, List.of(CLOSED),
				CLOSED, List.of(UNDER_REVIEW));

		for (ClaimStatus from : ClaimStatus.values()) {
			assertThat(ClaimLifecycle.options(from, ALL_MET).stream().map(StageOption::to).toList())
					.as("next stages from %s", from)
					.containsExactlyElementsOf(expected.get(from));
		}
	}

	@Test
	void blocksApprovalUntilAnAssessmentAcceptsLiability() {
		StageOption approve = option(UNDER_REVIEW, APPROVED, new LifecycleFacts(false, true, true));

		assertThat(approve.allowed()).isFalse();
		assertThat(approve.blockedReason()).isEqualTo("Record an assessment that accepts liability first");
	}

	@Test
	void blocksApprovalWithoutAReserve() {
		StageOption approve = option(UNDER_REVIEW, APPROVED, new LifecycleFacts(true, false, true));

		assertThat(approve.allowed()).isFalse();
		assertThat(approve.blockedReason()).isEqualTo("Set a reserve above zero first");
	}

	@Test
	void allowsApprovalWhenBothAreInPlace() {
		StageOption approve = option(UNDER_REVIEW, APPROVED, ALL_MET);

		assertThat(approve.allowed()).isTrue();
		assertThat(approve.blockedReason()).isNull();
	}

	@Test
	void blocksSettlementWhenNothingIsOutstanding() {
		StageOption settle = option(APPROVED, SETTLED, new LifecycleFacts(true, true, false));

		assertThat(settle.allowed()).isFalse();
		assertThat(settle.blockedReason()).isEqualTo("Nothing is outstanding to pay");
	}

	@Test
	void neverBlocksTheOtherMoves() {
		for (ClaimStatus from : ClaimStatus.values()) {
			ClaimLifecycle.options(from, NONE_MET).stream()
					.filter(option -> option.to() != APPROVED && option.to() != SETTLED)
					.forEach(option -> assertThat(option.allowed()).as("%s -> %s", from, option.to()).isTrue());
		}
	}

	private static StageOption option(ClaimStatus from, ClaimStatus to, LifecycleFacts facts) {
		return ClaimLifecycle.options(from, facts).stream()
				.filter(option -> option.to() == to)
				.findFirst()
				.orElseThrow();
	}
}
```

- [ ] **Step 2: Run them and confirm they fail**

Run: `cd backend && ./mvnw -q test -Dtest=ClaimLifecycleTest`

Expected: FAIL with `cannot find symbol` for `ClaimStatus`, `LifecycleFacts` and `ClaimLifecycle`.

- [ ] **Step 3: Write the lifecycle**

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimStatus.java`:

```java
package com.protectyou.workbench.claims;

/** Claim stages (design.md section 2.4, ADR 0005). */
public enum ClaimStatus {

	OPEN, UNDER_REVIEW, AWAITING_INFO, APPROVED, DECLINED, SETTLED, CLOSED;

	/** Still being worked out: no approve or decline decision yet. */
	public boolean isBeforeDecision() {
		return this == OPEN || this == UNDER_REVIEW || this == AWAITING_INFO;
	}

	/** Reserve released; outstanding and potential are zero. */
	public boolean isDeclinedOrClosed() {
		return this == DECLINED || this == CLOSED;
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/LifecycleFacts.java`:

```java
package com.protectyou.workbench.claims;

/** The facts the stage rules depend on, gathered from other modules by the caller. */
public record LifecycleFacts(boolean hasApprovingAssessment, boolean reserveAboveZero, boolean hasOutstanding) {
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/StageOption.java`:

```java
package com.protectyou.workbench.claims;

/** A stage the claim could move to next. blockedReason explains why it can't yet, and is null when allowed. */
public record StageOption(ClaimStatus to, boolean allowed, String blockedReason) {

	static StageOption allowed(ClaimStatus to) {
		return new StageOption(to, true, null);
	}

	static StageOption blocked(ClaimStatus to, String reason) {
		return new StageOption(to, false, reason);
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimLifecycle.java`:

```java
package com.protectyou.workbench.claims;

import java.util.List;
import java.util.Map;

import static com.protectyou.workbench.claims.ClaimStatus.APPROVED;
import static com.protectyou.workbench.claims.ClaimStatus.AWAITING_INFO;
import static com.protectyou.workbench.claims.ClaimStatus.CLOSED;
import static com.protectyou.workbench.claims.ClaimStatus.DECLINED;
import static com.protectyou.workbench.claims.ClaimStatus.OPEN;
import static com.protectyou.workbench.claims.ClaimStatus.SETTLED;
import static com.protectyou.workbench.claims.ClaimStatus.UNDER_REVIEW;

/**
 * Which stages a claim can move to, and why a move is blocked (design.md section 2.4).
 * The server is the only place these rules live; the UI shows what it is given.
 * Reasons required for Declined and reopen are asked for when moving (slice 4); they never block the option.
 */
public final class ClaimLifecycle {

	private static final Map<ClaimStatus, List<ClaimStatus>> NEXT = Map.of(
			OPEN, List.of(UNDER_REVIEW),
			UNDER_REVIEW, List.of(AWAITING_INFO, APPROVED, DECLINED),
			AWAITING_INFO, List.of(UNDER_REVIEW),
			APPROVED, List.of(SETTLED),
			DECLINED, List.of(CLOSED),
			SETTLED, List.of(CLOSED),
			CLOSED, List.of(UNDER_REVIEW));

	private ClaimLifecycle() {
	}

	public static List<StageOption> options(ClaimStatus from, LifecycleFacts facts) {
		return NEXT.get(from).stream().map(to -> option(to, facts)).toList();
	}

	private static StageOption option(ClaimStatus to, LifecycleFacts facts) {
		if (to == APPROVED && !facts.hasApprovingAssessment()) {
			return StageOption.blocked(to, "Record an assessment that accepts liability first");
		}
		if (to == APPROVED && !facts.reserveAboveZero()) {
			return StageOption.blocked(to, "Set a reserve above zero first");
		}
		if (to == SETTLED && !facts.hasOutstanding()) {
			return StageOption.blocked(to, "Nothing is outstanding to pay");
		}
		return StageOption.allowed(to);
	}
}
```

- [ ] **Step 4: Run the tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest=ClaimLifecycleTest`

Expected: `Tests run: 6, Failures: 0, Errors: 0`.

- [ ] **Step 5: Review, journal, commit**

```bash
git add backend
git commit -m "Add claim lifecycle rules with blocked reasons"
```

---

### Task 4: API contract file and generated frontend types

**Files:**
- Modify: `backend/pom.xml` (springdoc dependency)
- Modify: `backend/src/main/resources/application.properties` (springdoc settings)
- Create: `backend/src/main/java/com/protectyou/workbench/shared/ApiContractConfig.java`
- Modify: `backend/src/test/java/com/protectyou/workbench/shared/adjuster/WhoAmITestController.java` (path `/test/whoami`)
- Modify: `backend/src/test/java/com/protectyou/workbench/shared/adjuster/AdjusterApiTest.java` (same path)
- Create: `backend/src/test/java/com/protectyou/workbench/OpenApiContractTest.java`
- Create: `contract/openapi.json` (generated)
- Modify: `frontend/package.json` (`openapi-typescript`, `gen:api` script)
- Create: `frontend/src/api/schema.ts` (generated)
- Modify: `frontend/src/shared/AdjusterPicker.tsx` (use the generated type)
- Modify: `README.md` (API section)

**Interfaces:**
- **Produces:**
  - `contract/openapi.json`, compared on every backend build.
  - `frontend/src/api/schema.ts`, which exports `components` and `paths`. Frontend code takes response types from `components['schemas'][...]`.
  - `npm run gen:api` regenerates the TypeScript types after any contract change.
  - The convention that any controller method taking a `CurrentAdjuster` gets the `X-Adjuster-Id` header in the contract.

- [ ] **Step 1: Write the failing contract test**

Create `backend/src/test/java/com/protectyou/workbench/OpenApiContractTest.java`:

```java
package com.protectyou.workbench;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The API must match the committed contract (ADR 0013). A change to the API fails this test until
 * contract/openapi.json is regenerated, so every contract change shows up in review as a file diff.
 */
@IntegrationTest
class OpenApiContractTest {

	private static final Path CONTRACT = Path.of("..", "contract", "openapi.json");

	private static final String HOW_TO_UPDATE = "If the change is intended, run "
			+ "'cd backend && ./mvnw test -Dtest=OpenApiContractTest -Dcontract.update=true', "
			+ "then 'cd frontend && npm run gen:api', and commit both files.";

	@Autowired
	MockMvc mockMvc;

	@Test
	void matchesTheCommittedContract() throws Exception {
		String live = mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8) + "\n";

		if (Boolean.getBoolean("contract.update")) {
			Files.createDirectories(CONTRACT.getParent());
			Files.writeString(CONTRACT, live);
		}

		assertThat(CONTRACT).as("contract/openapi.json is missing. " + HOW_TO_UPDATE).exists();
		assertThat(live).as("The API no longer matches contract/openapi.json. " + HOW_TO_UPDATE)
				.isEqualTo(Files.readString(CONTRACT));
	}
}
```

- [ ] **Step 2: Run it and confirm it fails**

Run: `cd backend && ./mvnw -q test -Dtest=OpenApiContractTest`

Expected: FAIL with `Status expected:<200> but was:<404>`, because `/v3/api-docs` doesn't exist yet.

- [ ] **Step 3: Add springdoc**

In `backend/pom.xml`, add inside `<properties>`:

```xml
		<springdoc.version>3.3.0</springdoc.version>
```

and add as the first entry inside `<dependencies>`:

```xml
		<dependency>
			<!-- Generates the API contract (ADR 0013) and serves Swagger UI at /swagger-ui.html -->
			<groupId>org.springdoc</groupId>
			<artifactId>springdoc-openapi-starter-webmvc-ui</artifactId>
			<version>${springdoc.version}</version>
		</dependency>
```

Append to `backend/src/main/resources/application.properties`:

```properties

# API contract (ADR 0013): only the public API, keys sorted and pretty-printed so contract/openapi.json diffs cleanly.
springdoc.paths-to-match=/api/v1/**
springdoc.writer-with-order-by-keys=true
springdoc.writer-with-default-pretty-printer=true
```

- [ ] **Step 4: Shape the contract**

Create `backend/src/main/java/com/protectyou/workbench/shared/ApiContractConfig.java`:

```java
package com.protectyou.workbench.shared;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;

/** Shapes the generated OpenAPI contract, committed as contract/openapi.json (ADR 0013). */
@Configuration
class ApiContractConfig {

	static {
		// CurrentAdjuster comes from the X-Adjuster-Id header (documented below), not from the query or body.
		SpringDocUtils.getConfig().addRequestWrapperToIgnore(CurrentAdjuster.class);
	}

	@Bean
	OpenAPI claimsWorkbenchApi() {
		return new OpenAPI()
				.info(new Info()
						.title("Claims Workbench API")
						.version("v1")
						.description("API for the ProtectYou Claims Workbench. "
								+ "Errors are RFC 9457 problem details with a \"code\" property."))
				.servers(List.of(new Server().url("/").description("Same origin as the frontend")));
	}

	/** Documents X-Adjuster-Id on every operation whose handler takes a CurrentAdjuster. */
	@Bean
	OperationCustomizer adjusterHeader() {
		return (operation, handlerMethod) -> {
			boolean actsAsAdjuster = Arrays.stream(handlerMethod.getMethodParameters())
					.anyMatch(parameter -> parameter.getParameterType().equals(CurrentAdjuster.class));
			if (actsAsAdjuster) {
				operation.addParametersItem(new HeaderParameter()
						.name("X-Adjuster-Id")
						.required(true)
						.description("The adjuster making the request (ADR 0008)")
						.schema(new IntegerSchema().format("int64")));
			}
			return operation;
		};
	}

	/**
	 * Records always serialise every field, so every property is required. Fields that may be null carry
	 * {@code @Schema(nullable = true)}. For object fields swagger-core then writes {"type": "null", "$ref": ...},
	 * which no value can satisfy; this rewrites it to the OpenAPI 3.1 form oneOf [$ref, null].
	 */
	@Bean
	OpenApiCustomizer requiredAndNullableFields() {
		return openApi -> {
			if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
				return;
			}
			openApi.getComponents().getSchemas().values().forEach(ApiContractConfig::requireAllProperties);
		};
	}

	@SuppressWarnings({ "rawtypes", "unchecked" })
	private static void requireAllProperties(Schema schema) {
		Map<String, Schema> properties = schema.getProperties();
		if (properties == null || properties.isEmpty()) {
			return;
		}
		schema.setRequired(new ArrayList<>(properties.keySet()));
		properties.replaceAll((name, property) ->
				isNullableReference(property) ? nullableReference(property.get$ref()) : property);
	}

	private static boolean isNullableReference(Schema<?> property) {
		return property.get$ref() != null && property.getTypes() != null && property.getTypes().contains("null");
	}

	private static Schema<Object> nullableReference(String ref) {
		Schema<Object> reference = new Schema<>();
		reference.set$ref(ref);
		Schema<Object> nothing = new Schema<>();
		nothing.addType("null");
		Schema<Object> either = new Schema<>();
		either.setOneOf(List.of(reference, nothing));
		return either;
	}
}
```

- [ ] **Step 5: Keep the test-only endpoint out of the contract**

In `WhoAmITestController.java`, change `@GetMapping("/api/v1/test/whoami")` to `@GetMapping("/test/whoami")`. In `AdjusterApiTest.java`, replace every `"/api/v1/test/whoami"` with `"/test/whoami"` (4 places).

- [ ] **Step 6: Generate the contract and confirm the test passes**

```bash
cd backend
./mvnw -q test -Dtest=OpenApiContractTest -Dcontract.update=true
./mvnw -q test -Dtest='OpenApiContractTest,AdjusterApiTest'
cd .. && python3 -I -c "import json; d=json.load(open('contract/openapi.json')); print(sorted(d['paths'])); print(d['components']['schemas']['AdjusterResponse'])"
```

Expected:
- The first run creates `contract/openapi.json`.
- The second run reports `Tests run: 6, Failures: 0, Errors: 0`.
- Python prints `['/api/v1/adjusters']` and `{'properties': {'id': {'format': 'int64', 'type': 'integer'}, 'name': {'type': 'string'}}, 'required': ['id', 'name'], 'type': 'object'}`. There's no `/test/whoami` path.

- [ ] **Step 7: Generate the frontend types and use them**

```bash
cd frontend
npm install -D openapi-typescript
npm pkg set scripts.gen:api="openapi-typescript ../contract/openapi.json -o src/api/schema.ts"
npm run gen:api
```

Expected: `src/api/schema.ts` contains `AdjusterResponse: {` with `id: number;` and `name: string;`, and neither field is optional.

In `frontend/src/shared/AdjusterPicker.tsx`, replace

```tsx
interface Adjuster {
  id: number
  name: string
}
```

with

```tsx
import type { components } from '../api/schema'

type Adjuster = components['schemas']['AdjusterResponse']
```

and move that new `import type` line up to sit with the other imports.

- [ ] **Step 8: Document the contract in the README**

In `README.md`, add before the `## Repository layout` heading:

````markdown
## API contract

The backend generates its OpenAPI contract, and a copy is committed at [contract/openapi.json](contract/openapi.json). A backend test fails whenever the API and the committed file differ, so contract changes are always visible in review. The frontend's TypeScript types are generated from that file:

```bash
cd backend && ./mvnw test -Dtest=OpenApiContractTest -Dcontract.update=true   # after an intended API change
cd frontend && npm run gen:api
```

With the backend running, Swagger UI is at http://localhost:8080/swagger-ui.html.

````

- [ ] **Step 9: Run both test suites**

Run: `cd backend && ./mvnw verify` and `cd frontend && npm test && npm run build`

Expected: backend `Tests run: 45, Failures: 0, Errors: 0` and `BUILD SUCCESS`; frontend `Tests  9 passed (9)` and `✓ built in …`.

- [ ] **Step 10: Review, journal, commit**

```bash
git add backend contract frontend README.md
git commit -m "Generate the API contract, commit it, and derive frontend types from it"
```

---

### Task 5: Claim detail and estimates API

**Files:**
- Create: `backend/src/main/java/com/protectyou/workbench/shared/MoneyResponse.java`
- Create: `backend/src/main/java/com/protectyou/workbench/shared/error/NotFoundException.java`
- Create: `backend/src/main/java/com/protectyou/workbench/shared/repairer/Repairer.java`
- Create: `backend/src/main/java/com/protectyou/workbench/shared/repairer/RepairerRepository.java`
- Create: `backend/src/main/java/com/protectyou/workbench/shared/repairer/RepairerResponse.java`
- Create: `backend/src/main/java/com/protectyou/workbench/policies/Policy.java`
- Create: `backend/src/main/java/com/protectyou/workbench/policies/PolicyRepository.java`
- Create: `backend/src/main/java/com/protectyou/workbench/policies/PolicySummary.java`
- Create: `backend/src/main/java/com/protectyou/workbench/policies/PolicyService.java`
- Create: `backend/src/main/java/com/protectyou/workbench/assessments/Liability.java`
- Create: `backend/src/main/java/com/protectyou/workbench/assessments/Assessment.java`
- Create: `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentRepository.java`
- Create: `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentService.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimType.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/Market.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/Claim.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimRepository.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/RepairEstimate.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/RepairEstimateRepository.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimDetailResponse.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/EstimateResponse.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimQueryService.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimController.java`
- Create: `backend/src/test/java/com/protectyou/workbench/TestData.java`
- Create: `backend/src/test/java/com/protectyou/workbench/claims/ClaimDetailApiTest.java`
- Modify: `backend/src/test/java/com/protectyou/workbench/SampleDataTest.java` (every warning appears in the sample data)
- Modify: `contract/openapi.json` (regenerated), `frontend/src/api/schema.ts` (regenerated)

**Interfaces:**
- **Consumes:** `CoverageChecker`, `Exposure`, `ClaimLifecycle` (Tasks 1–3), `CurrentAdjuster`, `AdjusterRepository`, `Money`, and `ApiException`.
- **Produces:**
  - `GET /api/v1/claims/{claimId}` returns `ClaimDetailResponse`: `id`, `number`, `type`, `status`, `market`, `currency`, `version`, `reportedAt`, `assignedAdjuster {id,name}`, `repairer {id,name,city} | null`, `claimant {name, phone|null, email|null}`, `incident {date, location, lossType, description}`, `policy {...}`, `money {reserve, paid, outstanding, potential, latestEstimate|null}`, `warnings [{code, severity, message, amount|null}]` and `nextStages [{to, allowed, blockedReason|null}]`.
  - `GET /api/v1/claims/{claimId}/estimates` returns `[{id, amount, description, receivedAt, repairer}]`, newest first.
  - Both return 404 `NOT_FOUND` for an unknown claim and require `X-Adjuster-Id`.
  - `NotFoundException(String thing, long id)` gives the message `No <thing> with id <id>`.
  - `MoneyResponse.of(Money)` and `MoneyResponse.ofNullable(Money)`.
  - `PolicyService.summary(long)` returns a `PolicySummary`.
  - `AssessmentService.hasApprovingAssessment(long claimId)`.
  - **Test-side:** the `TestData` bean with `adjuster(name)`, `repairer(name)`, `claimFor(adjusterId)` returning a `ClaimSpec`, `insert(ClaimSpec)`, `estimate(...)` and `assessment(...)`.

- [ ] **Step 1: Write the test-data helper**

Create `backend/src/test/java/com/protectyou/workbench/TestData.java`:

```java
package com.protectyou.workbench;

import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Inserts rows for integration tests. @IntegrationTest rolls every test's rows back afterwards. */
@Component
public class TestData {

	private static final AtomicInteger SEQUENCE = new AtomicInteger();

	private final JdbcTemplate jdbc;

	TestData(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public long adjuster(String name) {
		return jdbc.queryForObject("insert into adjuster (name) values (?) returning id", Long.class, name);
	}

	public long repairer(String name) {
		return jdbc.queryForObject("insert into repairer (name, city) values (?, 'Test City') returning id", Long.class, name);
	}

	/** A claim shaped like the demo claim MC-2026-0012 unless changed: under review, reserve ₹70,000, excess ₹5,000, limit ₹5,00,000. */
	public ClaimSpec claimFor(long adjusterId) {
		return new ClaimSpec(adjusterId);
	}

	public long insert(ClaimSpec spec) {
		int n = SEQUENCE.incrementAndGet();
		Long policyId = jdbc.queryForObject("""
				insert into policy (number, holder_name, cover_type, start_date, end_date, status,
				                    limit_amount, excess_amount, currency)
				values (?, 'Test Holder', ?, ?::date, ?::date, ?, ?::numeric, ?::numeric, ?)
				returning id""", Long.class,
				"POL-TEST-" + n, spec.coverType, spec.policyStart, spec.policyEnd, spec.policyStatus,
				spec.limit, spec.excess, spec.currency);
		return jdbc.queryForObject("""
				insert into claim (number, type, status, market, currency, policy_id, assigned_adjuster_id, repairer_id,
				                   claimant_name, incident_date, incident_location, loss_type, incident_description,
				                   reported_at, reserve_amount, paid_amount)
				values (?, 'MOTOR', ?, 'IN_NORTH', ?, ?, ?, ?, 'Test Claimant', ?::date, 'Test Road', ?, 'Test incident',
				        now(), ?::numeric, ?::numeric)
				returning id""", Long.class,
				"MC-TEST-" + n, spec.status, spec.currency, policyId, spec.adjusterId, spec.repairerId,
				spec.incidentDate, spec.lossType, spec.reserve, spec.paid);
	}

	public void estimate(long claimId, long repairerId, String amount, String receivedAt) {
		jdbc.update("""
				insert into repair_estimate (claim_id, repairer_id, amount, description, received_at)
				values (?, ?, ?::numeric, 'Test estimate', ?::timestamptz)""", claimId, repairerId, amount, receivedAt);
	}

	/** An assessment with the given liability (ACCEPT, PARTIAL or DECLINE); amounts don't matter to the read side. */
	public void assessment(long claimId, String liability, long adjusterId) {
		jdbc.update("""
				insert into assessment (claim_id, liability, liability_percent, approved_amount, reserve_amount,
				                        created_by, created_at)
				values (?, ?, ?, 0, 0, ?, now())""",
				claimId, liability, "DECLINE".equals(liability) ? 0 : 100, adjusterId);
	}

	public static final class ClaimSpec {

		private final long adjusterId;
		private Long repairerId;
		private String status = "UNDER_REVIEW";
		private String currency = "INR";
		private String lossType = "OWN_DAMAGE";
		private String incidentDate = "2026-12-02";
		private String reserve = "70000.00";
		private String paid = "0.00";
		private String coverType = "COMPREHENSIVE";
		private String policyStatus = "ACTIVE";
		private String policyStart = "2026-04-01";
		private String policyEnd = "2027-03-31";
		private String limit = "500000.00";
		private String excess = "5000.00";

		private ClaimSpec(long adjusterId) {
			this.adjusterId = adjusterId;
		}

		public ClaimSpec repairer(long id) {
			repairerId = id;
			return this;
		}

		public ClaimSpec status(String value) {
			status = value;
			return this;
		}

		public ClaimSpec lossType(String value) {
			lossType = value;
			return this;
		}

		public ClaimSpec reserve(String value) {
			reserve = value;
			return this;
		}

		public ClaimSpec paid(String value) {
			paid = value;
			return this;
		}
	}
}
```

- [ ] **Step 2: Write the failing API tests**

Create `backend/src/test/java/com/protectyou/workbench/claims/ClaimDetailApiTest.java`:

```java
package com.protectyou.workbench.claims;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.protectyou.workbench.IntegrationTest;
import com.protectyou.workbench.TestData;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ClaimDetailApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	long adjusterId;
	long repairerId;

	@BeforeEach
	void setUp() {
		adjusterId = data.adjuster("Ananya Test");
		repairerId = data.repairer("Sharma Test Works");
	}

	@Test
	void returnsTheClaimWithItsPolicyIncidentAndMoney() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).repairer(repairerId));
		data.estimate(claimId, repairerId, "62000.00", "2026-12-04T11:00:00+05:30");
		data.estimate(claimId, repairerId, "85000.00", "2026-12-09T14:30:00+05:30");

		getClaim(claimId)
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UNDER_REVIEW"))
				.andExpect(jsonPath("$.version").value(0))
				.andExpect(jsonPath("$.assignedAdjuster.name").value("Ananya Test"))
				.andExpect(jsonPath("$.repairer.name").value("Sharma Test Works"))
				.andExpect(jsonPath("$.incident.lossType").value("OWN_DAMAGE"))
				.andExpect(jsonPath("$.policy.coverType").value("COMPREHENSIVE"))
				.andExpect(jsonPath("$.policy.limit.amount").value("500000.00"))
				.andExpect(jsonPath("$.money.reserve.amount").value("70000.00"))
				.andExpect(jsonPath("$.money.outstanding.amount").value("70000.00"))
				.andExpect(jsonPath("$.money.potential.amount").value("495000.00"))
				.andExpect(jsonPath("$.money.latestEstimate.amount").value("85000.00"))
				.andExpect(jsonPath("$.money.latestEstimate.currency").value("INR"));
	}

	@Test
	void raisesTheWarningsTheDemoClaimShouldShow() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).repairer(repairerId));
		data.estimate(claimId, repairerId, "85000.00", "2026-12-09T14:30:00+05:30");

		getClaim(claimId)
				.andExpect(jsonPath("$.warnings[*].code").value(contains("ESTIMATE_EXCEEDS_RESERVE", "EXCESS_APPLIES")))
				.andExpect(jsonPath("$.warnings[0].message").value("Latest estimate exceeds the reserve by"))
				.andExpect(jsonPath("$.warnings[0].amount.amount").value("15000.00"))
				.andExpect(jsonPath("$.warnings[1].severity").value("INFO"));
	}

	@Test
	void blocksApprovalUntilAnAssessmentAcceptsLiability() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));

		getClaim(claimId)
				.andExpect(jsonPath("$.nextStages[*].to").value(contains("AWAITING_INFO", "APPROVED", "DECLINED")))
				.andExpect(jsonPath("$.nextStages[0].allowed").value(true))
				.andExpect(jsonPath("$.nextStages[0].blockedReason").value(nullValue()))
				.andExpect(jsonPath("$.nextStages[1].allowed").value(false))
				.andExpect(jsonPath("$.nextStages[1].blockedReason").value("Record an assessment that accepts liability first"));
	}

	@Test
	void allowsApprovalOnceAnAssessmentAcceptsLiability() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));
		data.assessment(claimId, "ACCEPT", adjusterId);

		getClaim(claimId).andExpect(jsonPath("$.nextStages[1].allowed").value(true));
	}

	@Test
	void showsNoExposureOnceAClaimIsClosed() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).status("CLOSED").reserve("18000.00").paid("18000.00"));

		getClaim(claimId)
				.andExpect(jsonPath("$.money.paid.amount").value("18000.00"))
				.andExpect(jsonPath("$.money.outstanding.amount").value("0.00"))
				.andExpect(jsonPath("$.money.potential.amount").value("0.00"))
				.andExpect(jsonPath("$.nextStages[*].to").value(contains("UNDER_REVIEW")));
	}

	@Test
	void hasNoRepairerOrEstimateForATheftWithoutOne() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).lossType("THEFT"));

		getClaim(claimId)
				.andExpect(jsonPath("$.repairer").value(nullValue()))
				.andExpect(jsonPath("$.money.latestEstimate").value(nullValue()));
	}

	@Test
	void listsEstimatesNewestFirst() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).repairer(repairerId));
		data.estimate(claimId, repairerId, "62000.00", "2026-12-04T11:00:00+05:30");
		data.estimate(claimId, repairerId, "85000.00", "2026-12-09T14:30:00+05:30");

		mockMvc.perform(get("/api/v1/claims/{id}/estimates", claimId).header("X-Adjuster-Id", adjusterId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].amount.amount").value(contains("85000.00", "62000.00")))
				.andExpect(jsonPath("$[0].repairer.name").value("Sharma Test Works"))
				.andExpect(jsonPath("$[0].receivedAt").value("2026-12-09T09:00:00Z"));
	}

	@Test
	void reportsAnUnknownClaimAsNotFound() throws Exception {
		getClaim(999999)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"))
				.andExpect(jsonPath("$.detail").value("No claim with id 999999"));
	}

	@Test
	void requiresTheAdjusterHeader() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));

		mockMvc.perform(get("/api/v1/claims/{id}", claimId))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNKNOWN_ADJUSTER"));
	}

	private ResultActions getClaim(long claimId) throws Exception {
		return mockMvc.perform(get("/api/v1/claims/{id}", claimId).header("X-Adjuster-Id", adjusterId));
	}
}
```

- [ ] **Step 3: Run them and confirm they fail**

Run: `cd backend && ./mvnw -q test -Dtest=ClaimDetailApiTest`

Expected: FAIL. All 9 tests fail. Most get `Status expected:<200> but was:<404>` because the endpoint doesn't exist; the 401 test gets 404 too.

- [ ] **Step 4: Shared pieces: money in responses, not-found error, repairer**

Create `backend/src/main/java/com/protectyou/workbench/shared/MoneyResponse.java`:

```java
package com.protectyou.workbench.shared;

/** Money in API responses. The amount is a string ("70000.00") so it stays exact in JavaScript. */
public record MoneyResponse(String amount, String currency) {

	public static MoneyResponse of(Money money) {
		return new MoneyResponse(money.amount().toPlainString(), money.currency());
	}

	public static MoneyResponse ofNullable(Money money) {
		return money == null ? null : of(money);
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/shared/error/NotFoundException.java`:

```java
package com.protectyou.workbench.shared.error;

import org.springframework.http.HttpStatus;

public final class NotFoundException extends ApiException {

	public NotFoundException(String thing, long id) {
		super("No " + thing + " with id " + id);
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.NOT_FOUND;
	}

	@Override
	public String code() {
		return "NOT_FOUND";
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/shared/repairer/Repairer.java`:

```java
package com.protectyou.workbench.shared.repairer;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A partner repairer. Reference data used by claims, estimates and messaging. */
@Entity
@Table(name = "repairer")
public class Repairer {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String name;

	private String city;

	protected Repairer() {
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}

	public String getCity() {
		return city;
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/shared/repairer/RepairerRepository.java`:

```java
package com.protectyou.workbench.shared.repairer;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RepairerRepository extends JpaRepository<Repairer, Long> {
}
```

Create `backend/src/main/java/com/protectyou/workbench/shared/repairer/RepairerResponse.java`:

```java
package com.protectyou.workbench.shared.repairer;

public record RepairerResponse(long id, String name, String city) {

	public static RepairerResponse from(Repairer repairer) {
		return new RepairerResponse(repairer.getId(), repairer.getName(), repairer.getCity());
	}
}
```

- [ ] **Step 5: Policies module: entity and public service**

Create `backend/src/main/java/com/protectyou/workbench/policies/Policy.java`:

```java
package com.protectyou.workbench.policies;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.protectyou.workbench.shared.Money;

@Entity
@Table(name = "policy")
public class Policy {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String number;

	private String holderName;

	private String vehicleRegistration;

	@Enumerated(EnumType.STRING)
	private CoverType coverType;

	private LocalDate startDate;

	private LocalDate endDate;

	@Enumerated(EnumType.STRING)
	private PolicyStatus status;

	private BigDecimal limitAmount;

	private BigDecimal excessAmount;

	/** char(3) in the schema, so tell Hibernate's schema validation not to expect varchar. */
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(length = 3)
	private String currency;

	protected Policy() {
	}

	PolicySummary toSummary() {
		return new PolicySummary(id, number, holderName, vehicleRegistration, coverType, startDate, endDate, status,
				new Money(limitAmount, currency), new Money(excessAmount, currency));
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/policies/PolicyRepository.java`:

```java
package com.protectyou.workbench.policies;

import org.springframework.data.jpa.repository.JpaRepository;

/** Package-private: other modules go through PolicyService. */
interface PolicyRepository extends JpaRepository<Policy, Long> {
}
```

Create `backend/src/main/java/com/protectyou/workbench/policies/PolicySummary.java`:

```java
package com.protectyou.workbench.policies;

import java.time.LocalDate;

import com.protectyou.workbench.shared.Money;

/** What other modules may know about a policy. vehicleRegistration is null for property policies. */
public record PolicySummary(
		long id,
		String number,
		String holderName,
		String vehicleRegistration,
		CoverType coverType,
		LocalDate startDate,
		LocalDate endDate,
		PolicyStatus status,
		Money limit,
		Money excess) {
}
```

Create `backend/src/main/java/com/protectyou/workbench/policies/PolicyService.java`:

```java
package com.protectyou.workbench.policies;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.shared.error.NotFoundException;

/** The policies module's public face. */
@Service
public class PolicyService {

	private final PolicyRepository policies;

	PolicyService(PolicyRepository policies) {
		this.policies = policies;
	}

	@Transactional(readOnly = true)
	public PolicySummary summary(long policyId) {
		return policies.findById(policyId)
				.map(Policy::toSummary)
				.orElseThrow(() -> new NotFoundException("policy", policyId));
	}
}
```

- [ ] **Step 6: Assessments module: just enough for the approval rule**

Create `backend/src/main/java/com/protectyou/workbench/assessments/Liability.java`:

```java
package com.protectyou.workbench.assessments;

public enum Liability {
	ACCEPT, PARTIAL, DECLINE
}
```

Create `backend/src/main/java/com/protectyou/workbench/assessments/Assessment.java`:

```java
package com.protectyou.workbench.assessments;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Mapped only as far as the read side needs. Slice 5 maps the rest when assessments are recorded. */
@Entity
@Table(name = "assessment")
class Assessment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long claimId;

	@Enumerated(EnumType.STRING)
	private Liability liability;

	private Instant createdAt;

	protected Assessment() {
	}

	Liability getLiability() {
		return liability;
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentRepository.java`:

```java
package com.protectyou.workbench.assessments;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** Package-private: other modules go through AssessmentService. */
interface AssessmentRepository extends JpaRepository<Assessment, Long> {

	/** The current assessment: the newest one (assessments are append-only). */
	Optional<Assessment> findFirstByClaimIdOrderByCreatedAtDescIdDesc(Long claimId);
}
```

Create `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentService.java`:

```java
package com.protectyou.workbench.assessments;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The assessments module's public face. */
@Service
public class AssessmentService {

	private final AssessmentRepository assessments;

	AssessmentService(AssessmentRepository assessments) {
		this.assessments = assessments;
	}

	/** True when the current assessment accepts liability in full or in part. */
	@Transactional(readOnly = true)
	public boolean hasApprovingAssessment(long claimId) {
		return assessments.findFirstByClaimIdOrderByCreatedAtDescIdDesc(claimId)
				.map(assessment -> assessment.getLiability() != Liability.DECLINE)
				.orElse(false);
	}
}
```

- [ ] **Step 7: Claims module: entities and repositories**

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimType.java`:

```java
package com.protectyou.workbench.claims;

public enum ClaimType {
	MOTOR, PROPERTY
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/Market.java`:

```java
package com.protectyou.workbench.claims;

/** The six markets (ADR 0004): four Indian regions in INR, Singapore in SGD, the UAE in AED. */
public enum Market {
	IN_NORTH, IN_SOUTH, IN_EAST, IN_WEST, SG, AE
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/Claim.java`:

```java
package com.protectyou.workbench.claims;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.protectyou.workbench.policies.LossType;
import com.protectyou.workbench.shared.Money;

/**
 * A claim. Other modules' rows are referenced by id (policyId, repairerId, assignedAdjusterId),
 * not mapped as associations, so module boundaries stay explicit.
 */
@Entity
@Table(name = "claim")
public class Claim {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String number;

	@Enumerated(EnumType.STRING)
	private ClaimType type;

	@Enumerated(EnumType.STRING)
	private ClaimStatus status;

	@Enumerated(EnumType.STRING)
	private Market market;

	/** char(3) in the schema, so tell Hibernate's schema validation not to expect varchar. */
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(length = 3)
	private String currency;

	private Long policyId;

	private Long assignedAdjusterId;

	private Long repairerId;

	private String claimantName;

	private String claimantPhone;

	private String claimantEmail;

	private LocalDate incidentDate;

	private String incidentLocation;

	@Enumerated(EnumType.STRING)
	private LossType lossType;

	private String incidentDescription;

	private Instant reportedAt;

	private BigDecimal reserveAmount;

	private BigDecimal paidAmount;

	/** Detects conflicting edits (ADR 0015). */
	@Version
	private long version;

	private Long updatedBy;

	private Instant updatedAt;

	protected Claim() {
	}

	public Money reserve() {
		return new Money(reserveAmount, currency);
	}

	public Money paid() {
		return new Money(paidAmount, currency);
	}

	public Long getId() {
		return id;
	}

	public String getNumber() {
		return number;
	}

	public ClaimType getType() {
		return type;
	}

	public ClaimStatus getStatus() {
		return status;
	}

	public Market getMarket() {
		return market;
	}

	public String getCurrency() {
		return currency;
	}

	public Long getPolicyId() {
		return policyId;
	}

	public Long getAssignedAdjusterId() {
		return assignedAdjusterId;
	}

	public Long getRepairerId() {
		return repairerId;
	}

	public String getClaimantName() {
		return claimantName;
	}

	public String getClaimantPhone() {
		return claimantPhone;
	}

	public String getClaimantEmail() {
		return claimantEmail;
	}

	public LocalDate getIncidentDate() {
		return incidentDate;
	}

	public String getIncidentLocation() {
		return incidentLocation;
	}

	public LossType getLossType() {
		return lossType;
	}

	public String getIncidentDescription() {
		return incidentDescription;
	}

	public Instant getReportedAt() {
		return reportedAt;
	}

	public long getVersion() {
		return version;
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimRepository.java`:

```java
package com.protectyou.workbench.claims;

import org.springframework.data.jpa.repository.JpaRepository;

interface ClaimRepository extends JpaRepository<Claim, Long> {
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/RepairEstimate.java`:

```java
package com.protectyou.workbench.claims;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.protectyou.workbench.shared.Money;

/** A repairer's estimate. Amounts are in the claim's currency, so the caller supplies it. */
@Entity
@Table(name = "repair_estimate")
public class RepairEstimate {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long claimId;

	private Long repairerId;

	private BigDecimal amount;

	private String description;

	private Instant receivedAt;

	protected RepairEstimate() {
	}

	public Money amountIn(String currency) {
		return new Money(amount, currency);
	}

	public Long getId() {
		return id;
	}

	public Long getRepairerId() {
		return repairerId;
	}

	public String getDescription() {
		return description;
	}

	public Instant getReceivedAt() {
		return receivedAt;
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/RepairEstimateRepository.java`:

```java
package com.protectyou.workbench.claims;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface RepairEstimateRepository extends JpaRepository<RepairEstimate, Long> {

	List<RepairEstimate> findByClaimIdOrderByReceivedAtDescIdDesc(Long claimId);

	Optional<RepairEstimate> findFirstByClaimIdOrderByReceivedAtDescIdDesc(Long claimId);
}
```

- [ ] **Step 8: Response shapes**

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimDetailResponse.java`:

```java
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
			@Schema(nullable = true) MoneyResponse latestEstimate) {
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
```

Create `backend/src/main/java/com/protectyou/workbench/claims/EstimateResponse.java`:

```java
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
```

- [ ] **Step 9: The read service and controller**

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimQueryService.java`:

```java
package com.protectyou.workbench.claims;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.assessments.AssessmentService;
import com.protectyou.workbench.assessments.Exposure;
import com.protectyou.workbench.claims.ClaimDetailResponse.ClaimantResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.IncidentResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.MoneySummaryResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.PolicyResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.StageOptionResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.WarningResponse;
import com.protectyou.workbench.policies.CoverageChecker;
import com.protectyou.workbench.policies.CoverageFacts;
import com.protectyou.workbench.policies.PolicyService;
import com.protectyou.workbench.policies.PolicySummary;
import com.protectyou.workbench.policies.Warning;
import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.MoneyResponse;
import com.protectyou.workbench.shared.adjuster.AdjusterRepository;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;
import com.protectyou.workbench.shared.error.NotFoundException;
import com.protectyou.workbench.shared.repairer.Repairer;
import com.protectyou.workbench.shared.repairer.RepairerRepository;
import com.protectyou.workbench.shared.repairer.RepairerResponse;

/**
 * Builds the claim page's data. The claims module coordinates: it asks policies for the policy and
 * assessments for the approval fact, then applies the coverage, exposure and lifecycle rules.
 */
@Service
@Transactional(readOnly = true)
public class ClaimQueryService {

	private final ClaimRepository claims;
	private final RepairEstimateRepository repairEstimates;
	private final PolicyService policies;
	private final AssessmentService assessments;
	private final AdjusterRepository adjusters;
	private final RepairerRepository repairers;

	ClaimQueryService(ClaimRepository claims, RepairEstimateRepository repairEstimates, PolicyService policies,
			AssessmentService assessments, AdjusterRepository adjusters, RepairerRepository repairers) {
		this.claims = claims;
		this.repairEstimates = repairEstimates;
		this.policies = policies;
		this.assessments = assessments;
		this.adjusters = adjusters;
		this.repairers = repairers;
	}

	public ClaimDetailResponse detail(long claimId) {
		Claim claim = find(claimId);
		ClaimStatus status = claim.getStatus();
		PolicySummary policy = policies.summary(claim.getPolicyId());
		Money latestEstimate = repairEstimates.findFirstByClaimIdOrderByReceivedAtDescIdDesc(claimId)
				.map(estimate -> estimate.amountIn(claim.getCurrency()))
				.orElse(null);

		List<Warning> warnings = CoverageChecker.check(new CoverageFacts(policy.status(), policy.startDate(),
				policy.endDate(), policy.coverType(), policy.limit(), policy.excess(), claim.getIncidentDate(),
				claim.getLossType(), latestEstimate, claim.reserve(), status.isBeforeDecision()));
		Exposure exposure = Exposure.of(claim.reserve(), claim.paid(), policy.limit(), policy.excess(),
				status.isDeclinedOrClosed());
		Money zero = Money.zero(claim.getCurrency());
		List<StageOption> nextStages = ClaimLifecycle.options(status, new LifecycleFacts(
				assessments.hasApprovingAssessment(claimId),
				claim.reserve().isGreaterThan(zero),
				exposure.outstanding().isGreaterThan(zero)));

		return new ClaimDetailResponse(
				claim.getId(), claim.getNumber(), claim.getType(), status, claim.getMarket(), claim.getCurrency(),
				claim.getVersion(), claim.getReportedAt(),
				adjuster(claim.getAssignedAdjusterId()),
				claim.getRepairerId() == null ? null : repairer(claim.getRepairerId()),
				new ClaimantResponse(claim.getClaimantName(), claim.getClaimantPhone(), claim.getClaimantEmail()),
				new IncidentResponse(claim.getIncidentDate(), claim.getIncidentLocation(), claim.getLossType(),
						claim.getIncidentDescription()),
				PolicyResponse.from(policy),
				new MoneySummaryResponse(MoneyResponse.of(exposure.reserve()), MoneyResponse.of(exposure.paid()),
						MoneyResponse.of(exposure.outstanding()), MoneyResponse.of(exposure.potential()),
						MoneyResponse.ofNullable(latestEstimate)),
				warnings.stream().map(WarningResponse::from).toList(),
				nextStages.stream().map(StageOptionResponse::from).toList());
	}

	public List<EstimateResponse> estimates(long claimId) {
		Claim claim = find(claimId);
		List<RepairEstimate> rows = repairEstimates.findByClaimIdOrderByReceivedAtDescIdDesc(claimId);
		Map<Long, RepairerResponse> repairersById = repairers
				.findAllById(rows.stream().map(RepairEstimate::getRepairerId).distinct().toList())
				.stream()
				.collect(Collectors.toMap(Repairer::getId, RepairerResponse::from));
		return rows.stream()
				.map(estimate -> new EstimateResponse(estimate.getId(),
						MoneyResponse.of(estimate.amountIn(claim.getCurrency())), estimate.getDescription(),
						estimate.getReceivedAt(), repairersById.get(estimate.getRepairerId())))
				.toList();
	}

	private Claim find(long claimId) {
		return claims.findById(claimId).orElseThrow(() -> new NotFoundException("claim", claimId));
	}

	private AdjusterResponse adjuster(long adjusterId) {
		return adjusters.findById(adjusterId)
				.map(adjuster -> new AdjusterResponse(adjuster.getId(), adjuster.getName()))
				.orElseThrow(() -> new IllegalStateException("Claim refers to missing adjuster " + adjusterId));
	}

	private RepairerResponse repairer(long repairerId) {
		return repairers.findById(repairerId)
				.map(RepairerResponse::from)
				.orElseThrow(() -> new IllegalStateException("Claim refers to missing repairer " + repairerId));
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimController.java`:

```java
package com.protectyou.workbench.claims;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;

/**
 * Claim reads. Each method takes a CurrentAdjuster, which makes X-Adjuster-Id required
 * (design.md section 5) and documents the header in the contract.
 */
@RestController
@RequestMapping("/api/v1/claims")
class ClaimController {

	private final ClaimQueryService queries;

	ClaimController(ClaimQueryService queries) {
		this.queries = queries;
	}

	/** Method names become the contract's operationIds, so each one is unique across the API. */
	@GetMapping("/{claimId}")
	ClaimDetailResponse getClaim(@PathVariable long claimId, CurrentAdjuster adjuster) {
		return queries.detail(claimId);
	}

	@GetMapping("/{claimId}/estimates")
	List<EstimateResponse> listEstimates(@PathVariable long claimId, CurrentAdjuster adjuster) {
		return queries.estimates(claimId);
	}
}
```

- [ ] **Step 10: Run the API tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest=ClaimDetailApiTest`

Expected: `Tests run: 9, Failures: 0, Errors: 0`. If Hibernate's schema validation reports a wrong column type, the startup error names the column. Fix the mapping for that column (as was done for `currency` with `@JdbcTypeCode(SqlTypes.CHAR)`), not the schema.

- [ ] **Step 11: Check every warning appears in the sample data**

In `backend/src/test/java/com/protectyou/workbench/SampleDataTest.java`, add these imports:

```java
import java.util.Set;
import java.util.TreeSet;

import com.jayway.jsonpath.JsonPath;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
```

add the field

```java
	@Autowired
	MockMvc mockMvc;
```

and the test

```java
	@Test
	void showsEveryWarningSomewhereInTheSampleData() throws Exception {
		Set<String> codes = new TreeSet<>();
		for (long claimId = 1; claimId <= 25; claimId++) {
			String json = mockMvc.perform(get("/api/v1/claims/{id}", claimId).header("X-Adjuster-Id", 1))
					.andExpect(status().isOk())
					.andReturn().getResponse().getContentAsString();
			List<String> claimCodes = JsonPath.read(json, "$.warnings[*].code");
			codes.addAll(claimCodes);
		}

		assertThat(codes).containsExactlyInAnyOrder("POLICY_NOT_ACTIVE", "INCIDENT_OUTSIDE_POLICY_PERIOD",
				"LOSS_NOT_COVERED", "ESTIMATE_EXCEEDS_LIMIT", "ESTIMATE_EXCEEDS_RESERVE", "EXCESS_APPLIES");
	}
```

Run: `cd backend && ./mvnw -q test -Dtest=SampleDataTest`

Expected: `Tests run: 5, Failures: 0, Errors: 0`. This also proves all 25 sample claims render without errors.

- [ ] **Step 12: Watch the contract test catch the change, then update the contract**

Run: `cd backend && ./mvnw -q test -Dtest=OpenApiContractTest`

Expected: FAIL with `The API no longer matches contract/openapi.json`. This is the drift guard working.

```bash
./mvnw -q test -Dtest=OpenApiContractTest -Dcontract.update=true
cd .. && git diff --stat contract/openapi.json
python3 -I -c "
import json; d=json.load(open('contract/openapi.json')); s=d['components']['schemas']
print(sorted(d['paths']))
print(s['ClaimDetailResponse']['properties']['repairer'])
print(s['StageOptionResponse']['properties']['blockedReason'])
print([p['name'] for p in d['paths']['/api/v1/claims/{claimId}']['get']['parameters']])
print('parameters' in d['paths']['/api/v1/adjusters']['get'])"
cd frontend && npm run gen:api
```

Expected Python output:

```
['/api/v1/adjusters', '/api/v1/claims/{claimId}', '/api/v1/claims/{claimId}/estimates']
{'oneOf': [{'$ref': '#/components/schemas/RepairerResponse'}, {'type': 'null'}]}
{'type': ['string', 'null']}
['claimId', 'X-Adjuster-Id']
False
```

In the regenerated `frontend/src/api/schema.ts`, `ClaimDetailResponse` has `repairer: components["schemas"]["RepairerResponse"] | null;`.

- [ ] **Step 13: Run the whole backend suite**

Run: `cd backend && ./mvnw verify`

Expected: `Tests run: 55, Failures: 0, Errors: 0` and `BUILD SUCCESS`.

- [ ] **Step 14: Review, journal, commit**

```bash
git add backend contract frontend/src/api/schema.ts
git commit -m "Add claim detail and estimates API with warnings, exposure and next stages"
```

---

### Task 6: Frontend routing, formatting and labels

**Files:**
- Modify: `frontend/package.json` (`react-router`)
- Create: `frontend/src/shared/format.ts`
- Create: `frontend/src/shared/format.test.ts`
- Create: `frontend/src/shared/labels.ts`
- Create: `frontend/src/shared/labels.test.ts`
- Create: `frontend/src/api/queryClient.ts`
- Create: `frontend/src/api/queryClient.test.ts`
- Create: `frontend/src/features/caseload/CaseloadPlaceholder.tsx`
- Modify: `frontend/src/main.tsx`
- Modify: `frontend/src/App.tsx`
- Modify: `frontend/src/test/render.tsx` (router, `route` option)

**Interfaces:**
- **Consumes:** generated `components` types (Task 5).
- **Produces:**
  - `formatMoney(money: { amount: string; currency: string }): string`
  - `formatDate(isoDate: string): string`, a calendar date read as UTC so the day never shifts.
  - `formatDateTime(isoInstant: string): string`, shown in the viewer's time zone.
  - The label maps `claimStatusLabel`, `claimTypeLabel`, `coverTypeLabel`, `lossTypeLabel`, `policyStatusLabel` and `marketLabel`, plus `stageActionLabel(from, to)` and the type aliases `ClaimStatus` and friends.
  - `createQueryClient()` and `shouldRetry(failureCount, error)`.
  - `renderWithProviders(ui, { route })`, which now also wraps the UI in a `MemoryRouter`.

- [ ] **Step 1: Write the failing tests**

Create `frontend/src/shared/format.test.ts`:

```ts
import { describe, expect, it } from 'vitest'
import { formatDate, formatMoney } from './format'

describe('formatMoney', () => {
  it('groups rupees the Indian way', () => {
    expect(formatMoney({ amount: '120000.00', currency: 'INR' })).toBe('₹1,20,000')
    expect(formatMoney({ amount: '12500000.00', currency: 'INR' })).toBe('₹1,25,00,000')
  })

  it('shows paise only when there are some', () => {
    expect(formatMoney({ amount: '57499.50', currency: 'INR' })).toBe('₹57,499.50')
  })

  it('keeps the currency code for other currencies', () => {
    expect(formatMoney({ amount: '4200.00', currency: 'SGD' }).replace(/\s/g, ' ')).toBe('SGD 4,200')
  })
})

describe('formatDate', () => {
  it('shows a calendar date as day, short month and year', () => {
    expect(formatDate('2026-12-02')).toBe('02 Dec 2026')
  })
})
```

Create `frontend/src/shared/labels.test.ts`:

```ts
import { describe, expect, it } from 'vitest'
import { stageActionLabel } from './labels'

describe('stageActionLabel', () => {
  it('names a move back to review by where it comes from', () => {
    expect(stageActionLabel('OPEN', 'UNDER_REVIEW')).toBe('Start review')
    expect(stageActionLabel('AWAITING_INFO', 'UNDER_REVIEW')).toBe('Resume review')
    expect(stageActionLabel('CLOSED', 'UNDER_REVIEW')).toBe('Reopen')
  })

  it('names the decision moves as actions', () => {
    expect(stageActionLabel('UNDER_REVIEW', 'APPROVED')).toBe('Approve')
    expect(stageActionLabel('UNDER_REVIEW', 'DECLINED')).toBe('Decline')
    expect(stageActionLabel('UNDER_REVIEW', 'AWAITING_INFO')).toBe('Request info')
  })

  it('names the closing moves as actions', () => {
    expect(stageActionLabel('APPROVED', 'SETTLED')).toBe('Settle')
    expect(stageActionLabel('SETTLED', 'CLOSED')).toBe('Close')
  })
})
```

Create `frontend/src/api/queryClient.test.ts`:

```ts
import { describe, expect, it } from 'vitest'
import { ApiError } from './client'
import { shouldRetry } from './queryClient'

describe('shouldRetry', () => {
  it('never retries a client error, which would fail the same way again', () => {
    expect(shouldRetry(0, new ApiError(404))).toBe(false)
    expect(shouldRetry(0, new ApiError(409))).toBe(false)
  })

  it('retries a server error twice', () => {
    expect(shouldRetry(0, new ApiError(503))).toBe(true)
    expect(shouldRetry(1, new ApiError(503))).toBe(true)
    expect(shouldRetry(2, new ApiError(503))).toBe(false)
  })

  it('retries a network failure', () => {
    expect(shouldRetry(0, new TypeError('Failed to fetch'))).toBe(true)
  })
})
```

- [ ] **Step 2: Run them and confirm they fail**

Run: `cd frontend && npm test`

Expected: FAIL with `Failed to resolve import "./format"`, `"./labels"` and `"./queryClient"`. The 9 existing tests still pass.

- [ ] **Step 3: Write the formatting, labels and retry policy**

Create `frontend/src/shared/format.ts`:

```ts
/** Money as the API sends it: an exact decimal string plus an ISO currency code. */
export interface MoneyValue {
  amount: string
  currency: string
}

/** Indian digit grouping for every currency (ADR 0004): ₹1,20,000. Paise appear only when non-zero. */
export function formatMoney({ amount, currency }: MoneyValue): string {
  const value = Number(amount)
  const whole = Number.isInteger(value)
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency,
    minimumFractionDigits: whole ? 0 : 2,
    maximumFractionDigits: 2,
  }).format(value)
}

const calendarDate = new Intl.DateTimeFormat('en-IN', {
  day: '2-digit',
  month: 'short',
  year: 'numeric',
  timeZone: 'UTC',
})

/** A calendar date such as 2026-12-02, shown as 02 Dec 2026. Read as UTC so the day never shifts. */
export function formatDate(isoDate: string): string {
  return calendarDate.format(new Date(`${isoDate}T00:00:00Z`))
}

const moment = new Intl.DateTimeFormat('en-IN', {
  day: '2-digit',
  month: 'short',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})

/** A point in time such as 2026-12-09T09:00:00Z, shown in the viewer's time zone. */
export function formatDateTime(isoInstant: string): string {
  return moment.format(new Date(isoInstant))
}
```

Create `frontend/src/shared/labels.ts`:

```ts
import type { components } from '../api/schema'

type Schemas = components['schemas']
export type ClaimStatus = Schemas['ClaimDetailResponse']['status']
export type ClaimType = Schemas['ClaimDetailResponse']['type']
export type Market = Schemas['ClaimDetailResponse']['market']
export type CoverType = Schemas['PolicyResponse']['coverType']
export type PolicyStatus = Schemas['PolicyResponse']['status']
export type LossType = Schemas['IncidentResponse']['lossType']

export const claimStatusLabel: Record<ClaimStatus, string> = {
  OPEN: 'Open',
  UNDER_REVIEW: 'Under review',
  AWAITING_INFO: 'Awaiting info',
  APPROVED: 'Approved',
  DECLINED: 'Declined',
  SETTLED: 'Settled',
  CLOSED: 'Closed',
}

export const claimTypeLabel: Record<ClaimType, string> = { MOTOR: 'Motor', PROPERTY: 'Property' }

export const marketLabel: Record<Market, string> = {
  IN_NORTH: 'India North',
  IN_SOUTH: 'India South',
  IN_EAST: 'India East',
  IN_WEST: 'India West',
  SG: 'Singapore',
  AE: 'UAE',
}

export const coverTypeLabel: Record<CoverType, string> = {
  COMPREHENSIVE: 'Comprehensive',
  THIRD_PARTY_ONLY: 'Third-party only',
  PROPERTY_STANDARD: 'Property standard',
}

export const policyStatusLabel: Record<PolicyStatus, string> = {
  ACTIVE: 'Active',
  CANCELLED: 'Cancelled',
  LAPSED: 'Lapsed',
}

export const lossTypeLabel: Record<LossType, string> = {
  OWN_DAMAGE: 'Own damage',
  THIRD_PARTY: 'Third-party liability',
  THEFT: 'Theft',
  FIRE: 'Fire',
  WATER_DAMAGE: 'Water damage',
}

const actionByTarget: Record<ClaimStatus, string> = {
  OPEN: 'Open',
  UNDER_REVIEW: 'Start review',
  AWAITING_INFO: 'Request info',
  APPROVED: 'Approve',
  DECLINED: 'Decline',
  SETTLED: 'Settle',
  CLOSED: 'Close',
}

/** Button text for moving a claim from one stage to another. */
export function stageActionLabel(from: ClaimStatus, to: ClaimStatus): string {
  if (to === 'UNDER_REVIEW' && from === 'AWAITING_INFO') return 'Resume review'
  if (to === 'UNDER_REVIEW' && from === 'CLOSED') return 'Reopen'
  return actionByTarget[to]
}
```

Create `frontend/src/api/queryClient.ts`:

```ts
import { QueryClient } from '@tanstack/react-query'
import { ApiError } from './client'

/** Retry server errors and network failures twice. Never retry a 4xx: it will fail the same way again. */
export function shouldRetry(failureCount: number, error: unknown): boolean {
  if (error instanceof ApiError && error.status < 500) return false
  return failureCount < 2
}

/** The app's query client. Freshness is set per query (design.md section 3); this only sets the retry policy. */
export function createQueryClient(): QueryClient {
  return new QueryClient({ defaultOptions: { queries: { retry: shouldRetry } } })
}
```

- [ ] **Step 4: Run the tests and confirm they pass**

Run: `cd frontend && npm test`

Expected: `Tests  19 passed (19)`.

- [ ] **Step 5: Add routing**

```bash
cd frontend && npm install react-router
```

Replace `frontend/src/test/render.tsx`:

```tsx
import { MantineProvider } from '@mantine/core'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import type { ReactElement } from 'react'
import { MemoryRouter } from 'react-router'

/**
 * Renders a component with the same providers the app uses, at the given route.
 * Queries never retry, so failures show immediately.
 */
export function renderWithProviders(ui: ReactElement, { route = '/' }: { route?: string } = {}) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <MantineProvider env="test">
      <QueryClientProvider client={queryClient}>
        <MemoryRouter initialEntries={[route]}>{ui}</MemoryRouter>
      </QueryClientProvider>
    </MantineProvider>,
  )
}
```

Create `frontend/src/features/caseload/CaseloadPlaceholder.tsx`:

```tsx
import { Anchor, Stack, Text, Title } from '@mantine/core'
import { Link } from 'react-router'

/** Stands in for the caseload until slice 6 builds it. */
export function CaseloadPlaceholder() {
  return (
    <Stack gap="xs">
      <Title order={2}>Caseload</Title>
      <Text c="dimmed">The caseload list isn't built yet. Until then, open the demo claim directly:</Text>
      <Anchor component={Link} to="/claims/12">
        MC-2026-0012 · Rohan Iyer
      </Anchor>
    </Stack>
  )
}
```

Replace `frontend/src/main.tsx`:

```tsx
import '@mantine/core/styles.css'
import { MantineProvider } from '@mantine/core'
import { QueryClientProvider } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router'
import { createQueryClient } from './api/queryClient'
import App from './App.tsx'

const queryClient = createQueryClient()

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <MantineProvider>
      <QueryClientProvider client={queryClient}>
        <BrowserRouter>
          <App />
        </BrowserRouter>
      </QueryClientProvider>
    </MantineProvider>
  </StrictMode>,
)
```

Replace `frontend/src/App.tsx`:

```tsx
import { Anchor, AppShell, Group, Title } from '@mantine/core'
import { Link, Route, Routes } from 'react-router'
import { CaseloadPlaceholder } from './features/caseload/CaseloadPlaceholder'
import { AdjusterPicker } from './shared/AdjusterPicker'
import { BackendStatus } from './shared/BackendStatus'

export default function App() {
  return (
    <AppShell header={{ height: 56 }} padding="md">
      <AppShell.Header>
        <Group h="100%" px="md" justify="space-between">
          <Anchor component={Link} to="/" underline="never" c="inherit">
            <Title order={3}>Claims Workbench</Title>
          </Anchor>
          <Group gap="lg">
            <AdjusterPicker />
            <BackendStatus />
          </Group>
        </Group>
      </AppShell.Header>
      <AppShell.Main>
        <Routes>
          <Route path="/" element={<CaseloadPlaceholder />} />
        </Routes>
      </AppShell.Main>
    </AppShell>
  )
}
```

- [ ] **Step 6: Run tests, build and lint**

Run: `cd frontend && npm test && npm run build && ./node_modules/.bin/oxlint`

Expected: `Tests  19 passed (19)`, `✓ built in …`, and lint exit code 0.

- [ ] **Step 7: Review, journal, commit**

```bash
git add frontend
git commit -m "Add routing, en-IN formatting, labels and retry policy to the frontend"
```

---

### Task 7: Claim page

**Files:**
- Create: `frontend/src/shared/Panel.tsx`
- Create: `frontend/src/features/claim/api.ts`
- Create: `frontend/src/features/claim/ClaimPage.tsx`
- Create: `frontend/src/features/claim/ClaimHeader.tsx`
- Create: `frontend/src/features/claim/WarningsBanner.tsx`
- Create: `frontend/src/features/claim/DetailPanels.tsx`
- Create: `frontend/src/features/claim/EstimatesPanel.tsx`
- Create: `frontend/src/features/claim/testFixtures.ts`
- Create: `frontend/src/features/claim/ClaimPage.test.tsx`
- Modify: `frontend/src/App.tsx` (the `/claims/:claimId` route)

**Interfaces:**
- **Consumes:** `GET /api/v1/claims/{id}` and `/estimates` (Task 5), and `formatMoney`, `formatDate`, `formatDateTime`, the labels and `renderWithProviders` (Task 6).
- **Produces:**
  - The `/claims/:claimId` page.
  - Query keys `['claim', id]` and `['claim', id, 'estimates']`. Slice 4 invalidates these after a stage change.
  - Types `ClaimDetail`, `Estimate` and `Warning` from `features/claim/api.ts`.

- [ ] **Step 1: Write the test fixture and the failing tests**

Create `frontend/src/features/claim/testFixtures.ts`:

```ts
import type { ClaimDetail, Estimate } from './api'

const inr = (amount: string) => ({ amount, currency: 'INR' })

/** The demo claim MC-2026-0012 as the API returns it. */
export const demoClaim: ClaimDetail = {
  id: 12,
  number: 'MC-2026-0012',
  type: 'MOTOR',
  status: 'UNDER_REVIEW',
  market: 'IN_NORTH',
  currency: 'INR',
  version: 0,
  reportedAt: '2026-12-02T14:00:00Z',
  assignedAdjuster: { id: 1, name: 'Ananya Rao' },
  repairer: { id: 1, name: 'Sharma Auto Works', city: 'New Delhi' },
  claimant: { name: 'Rohan Iyer', phone: '+91 98100 45678', email: 'rohan.iyer@example.com' },
  incident: {
    date: '2026-12-02',
    location: 'Outer Ring Road, Munirka, New Delhi',
    lossType: 'OWN_DAMAGE',
    description: 'Rear-ended by a bus at a red light.',
  },
  policy: {
    id: 12,
    number: 'POL-MTR-10012',
    holderName: 'Rohan Iyer',
    vehicleRegistration: 'DL 3C AB 1234',
    coverType: 'COMPREHENSIVE',
    startDate: '2026-04-01',
    endDate: '2027-03-31',
    status: 'ACTIVE',
    limit: inr('500000.00'),
    excess: inr('5000.00'),
  },
  money: {
    reserve: inr('70000.00'),
    paid: inr('0.00'),
    outstanding: inr('70000.00'),
    potential: inr('495000.00'),
    latestEstimate: inr('85000.00'),
  },
  warnings: [
    { code: 'ESTIMATE_EXCEEDS_RESERVE', severity: 'WARNING', message: 'Latest estimate exceeds the reserve by', amount: inr('15000.00') },
    { code: 'EXCESS_APPLIES', severity: 'INFO', message: 'Excess applies:', amount: inr('5000.00') },
  ],
  nextStages: [
    { to: 'AWAITING_INFO', allowed: true, blockedReason: null },
    { to: 'APPROVED', allowed: false, blockedReason: 'Record an assessment that accepts liability first' },
    { to: 'DECLINED', allowed: true, blockedReason: null },
  ],
}

export const demoEstimates: Estimate[] = [
  {
    id: 9,
    amount: inr('85000.00'),
    description: 'Revised after strip-down',
    receivedAt: '2026-12-09T09:00:00Z',
    repairer: { id: 1, name: 'Sharma Auto Works', city: 'New Delhi' },
  },
  {
    id: 8,
    amount: inr('62000.00'),
    description: 'Initial estimate',
    receivedAt: '2026-12-04T05:30:00Z',
    repairer: { id: 1, name: 'Sharma Auto Works', city: 'New Delhi' },
  },
]
```

Create `frontend/src/features/claim/ClaimPage.test.tsx`:

```tsx
import { screen, within } from '@testing-library/react'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { ClaimPage } from './ClaimPage'
import { demoClaim, demoEstimates } from './testFixtures'

function serveClaim() {
  server.use(
    http.get('/api/v1/claims/12', () => HttpResponse.json(demoClaim)),
    http.get('/api/v1/claims/12/estimates', () => HttpResponse.json(demoEstimates)),
  )
}

function renderClaimPage() {
  renderWithProviders(
    <Routes>
      <Route path="/claims/:claimId" element={<ClaimPage />} />
    </Routes>,
    { route: '/claims/12' },
  )
}

describe('ClaimPage', () => {
  it('shows the claim with its money in Indian digit grouping', async () => {
    serveClaim()
    renderClaimPage()

    expect(await screen.findByRole('heading', { name: 'MC-2026-0012' })).toBeInTheDocument()
    expect(screen.getByText('Rear-ended by a bus at a red light.')).toBeInTheDocument()
    expect(screen.getByText('₹4,95,000')).toBeInTheDocument()
    expect(screen.getByText('₹5,00,000')).toBeInTheDocument()
  })

  it('shows each warning with its amount', async () => {
    serveClaim()
    renderClaimPage()

    expect(await screen.findByText('Latest estimate exceeds the reserve by ₹15,000')).toBeInTheDocument()
    expect(screen.getByText('Excess applies: ₹5,000')).toBeInTheDocument()
  })

  it('disables a blocked stage and says why', async () => {
    serveClaim()
    renderClaimPage()

    expect(await screen.findByRole('button', { name: 'Approve' })).toBeDisabled()
    expect(screen.getByText('Approve: Record an assessment that accepts liability first')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Request info' })).toBeEnabled()
  })

  it('lists repair estimates newest first', async () => {
    serveClaim()
    renderClaimPage()

    const rows = within(await screen.findByRole('table')).getAllByRole('row')
    expect(rows[1]).toHaveTextContent('₹85,000')
    expect(rows[1]).toHaveTextContent('Latest')
    expect(rows[2]).toHaveTextContent('₹62,000')
  })

  it('keeps the claim usable when estimates fail to load', async () => {
    server.use(
      http.get('/api/v1/claims/12', () => HttpResponse.json(demoClaim)),
      http.get('/api/v1/claims/12/estimates', () => new HttpResponse(null, { status: 500 })),
    )
    renderClaimPage()

    expect(await screen.findByText("Couldn't load repair estimates")).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'MC-2026-0012' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Retry' })).toBeInTheDocument()
  })

  it('says when a claim does not exist', async () => {
    server.use(
      http.get('/api/v1/claims/12', () =>
        HttpResponse.json(
          { title: 'Not Found', status: 404, detail: 'No claim with id 12', code: 'NOT_FOUND' },
          { status: 404, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    )
    renderClaimPage()

    expect(await screen.findByText('Claim not found')).toBeInTheDocument()
  })
})
```

- [ ] **Step 2: Run them and confirm they fail**

Run: `cd frontend && npm test`

Expected: FAIL with `Failed to resolve import "./api"` from `testFixtures.ts`, or `"./ClaimPage"`.

- [ ] **Step 3: Queries and shared panel layout**

Create `frontend/src/features/claim/api.ts`:

```ts
import { useQuery } from '@tanstack/react-query'
import { getJson } from '../../api/client'
import type { components } from '../../api/schema'

export type ClaimDetail = components['schemas']['ClaimDetailResponse']
export type Estimate = components['schemas']['EstimateResponse']
export type Warning = components['schemas']['WarningResponse']

/** The claim page's main data. Refetched when the tab regains focus (TanStack Query default, design.md section 3). */
export function useClaim(claimId: number, enabled: boolean) {
  return useQuery({
    queryKey: ['claim', claimId],
    queryFn: ({ signal }) => getJson<ClaimDetail>(`/api/v1/claims/${claimId}`, signal),
    enabled,
  })
}

/** Loaded separately so a failure here doesn't take the rest of the claim page down. */
export function useEstimates(claimId: number) {
  return useQuery({
    queryKey: ['claim', claimId, 'estimates'],
    queryFn: ({ signal }) => getJson<Estimate[]>(`/api/v1/claims/${claimId}/estimates`, signal),
  })
}
```

Create `frontend/src/shared/Panel.tsx`:

```tsx
import { Card, Text, Title } from '@mantine/core'
import type { ReactNode } from 'react'

export function Panel({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Card withBorder padding="md">
      <Title order={4} mb="sm">
        {title}
      </Title>
      {children}
    </Card>
  )
}

/** A labelled value inside a panel. */
export function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <Text size="xs" c="dimmed">
        {label}
      </Text>
      <Text size="sm">{children}</Text>
    </div>
  )
}
```

- [ ] **Step 4: Header, warnings and detail panels**

Create `frontend/src/features/claim/ClaimHeader.tsx`:

```tsx
import { Badge, Button, Card, Group, Stack, Text, Title } from '@mantine/core'
import { formatDateTime } from '../../shared/format'
import { claimStatusLabel, claimTypeLabel, marketLabel, stageActionLabel } from '../../shared/labels'
import type { ClaimDetail } from './api'

/**
 * Claim identity and the stages it can move to. Blocked moves are disabled, with their reason as visible text.
 * The buttons start doing something in slice 4.
 */
export function ClaimHeader({ claim }: { claim: ClaimDetail }) {
  const blocked = claim.nextStages.filter((stage) => !stage.allowed)

  return (
    <Card withBorder padding="md">
      <Group justify="space-between" align="flex-start">
        <Stack gap={4}>
          <Group gap="sm">
            <Title order={2}>{claim.number}</Title>
            <Badge variant="light">{claimStatusLabel[claim.status]}</Badge>
          </Group>
          <Text size="sm" c="dimmed">
            {claim.claimant.name} · {claimTypeLabel[claim.type]} · {marketLabel[claim.market]} · Adjuster{' '}
            {claim.assignedAdjuster.name} · Reported {formatDateTime(claim.reportedAt)}
          </Text>
        </Stack>
        <Group gap="xs">
          {claim.nextStages.map((stage) => (
            <Button
              key={stage.to}
              disabled={!stage.allowed}
              variant={stage.to === 'DECLINED' ? 'outline' : 'filled'}
              color={stage.to === 'DECLINED' ? 'red' : undefined}
            >
              {stageActionLabel(claim.status, stage.to)}
            </Button>
          ))}
        </Group>
      </Group>
      {blocked.map((stage) => (
        <Text key={stage.to} size="sm" c="dimmed" ta="right" mt="xs">
          {stageActionLabel(claim.status, stage.to)}: {stage.blockedReason}
        </Text>
      ))}
    </Card>
  )
}
```

Create `frontend/src/features/claim/WarningsBanner.tsx`:

```tsx
import { Alert, Stack } from '@mantine/core'
import { formatMoney } from '../../shared/format'
import type { Warning } from './api'

export function WarningsBanner({ warnings }: { warnings: Warning[] }) {
  if (warnings.length === 0) return null
  return (
    <Stack gap="xs">
      {warnings.map((warning) => (
        <Alert key={warning.code} variant="light" color={warning.severity === 'WARNING' ? 'orange' : 'blue'}>
          {warning.amount ? `${warning.message} ${formatMoney(warning.amount)}` : warning.message}
        </Alert>
      ))}
    </Stack>
  )
}
```

Create `frontend/src/features/claim/DetailPanels.tsx`:

```tsx
import { SimpleGrid, Text } from '@mantine/core'
import { formatDate, formatMoney } from '../../shared/format'
import { coverTypeLabel, lossTypeLabel, policyStatusLabel } from '../../shared/labels'
import { Field, Panel } from '../../shared/Panel'
import type { ClaimDetail } from './api'

export function IncidentPanel({ claim }: { claim: ClaimDetail }) {
  const { incident, claimant } = claim
  return (
    <Panel title="Incident">
      <SimpleGrid cols={{ base: 1, sm: 2 }}>
        <Field label="Date">{formatDate(incident.date)}</Field>
        <Field label="Type of loss">{lossTypeLabel[incident.lossType]}</Field>
        <Field label="Location">{incident.location}</Field>
        <Field label="Claimant">
          {[claimant.name, claimant.phone, claimant.email].filter(Boolean).join(' · ')}
        </Field>
      </SimpleGrid>
      <Text size="sm" mt="sm">
        {incident.description}
      </Text>
    </Panel>
  )
}

export function PolicyPanel({ claim }: { claim: ClaimDetail }) {
  const { policy } = claim
  return (
    <Panel title="Policy and coverage">
      <SimpleGrid cols={{ base: 1, sm: 2 }}>
        <Field label="Policy">{policy.number}</Field>
        <Field label="Holder">{policy.holderName}</Field>
        <Field label="Cover">{coverTypeLabel[policy.coverType]}</Field>
        <Field label="Status">{policyStatusLabel[policy.status]}</Field>
        <Field label="Period">
          {formatDate(policy.startDate)} – {formatDate(policy.endDate)}
        </Field>
        {policy.vehicleRegistration && <Field label="Vehicle">{policy.vehicleRegistration}</Field>}
        <Field label="Limit">{formatMoney(policy.limit)}</Field>
        <Field label="Excess">{formatMoney(policy.excess)}</Field>
      </SimpleGrid>
    </Panel>
  )
}

export function MoneyPanel({ money }: { money: ClaimDetail['money'] }) {
  return (
    <Panel title="Money">
      <SimpleGrid cols={2}>
        <Field label="Reserve">{formatMoney(money.reserve)}</Field>
        <Field label="Paid">{formatMoney(money.paid)}</Field>
        <Field label="Outstanding">{formatMoney(money.outstanding)}</Field>
        <Field label="Potential (worst case)">{formatMoney(money.potential)}</Field>
        <Field label="Latest estimate">
          {money.latestEstimate ? formatMoney(money.latestEstimate) : 'No estimate yet'}
        </Field>
      </SimpleGrid>
    </Panel>
  )
}
```

- [ ] **Step 5: Estimates panel and the page**

Create `frontend/src/features/claim/EstimatesPanel.tsx`:

```tsx
import { Alert, Badge, Button, Group, Loader, Table, Text } from '@mantine/core'
import { formatDateTime, formatMoney } from '../../shared/format'
import { Panel } from '../../shared/Panel'
import { useEstimates } from './api'

export function EstimatesPanel({ claimId }: { claimId: number }) {
  const estimates = useEstimates(claimId)

  return (
    <Panel title="Repair estimates">
      {estimates.isPending && <Loader size="sm" aria-label="Loading repair estimates" />}
      {estimates.isError && (
        <Alert color="red" variant="light" title="Couldn't load repair estimates">
          <Button size="xs" variant="light" onClick={() => void estimates.refetch()}>
            Retry
          </Button>
        </Alert>
      )}
      {estimates.isSuccess && estimates.data.length === 0 && (
        <Text size="sm" c="dimmed">
          No estimates yet
        </Text>
      )}
      {estimates.isSuccess && estimates.data.length > 0 && (
        <Table>
          <Table.Thead>
            <Table.Tr>
              <Table.Th>Received</Table.Th>
              <Table.Th>Repairer</Table.Th>
              <Table.Th>Amount</Table.Th>
              <Table.Th>Details</Table.Th>
            </Table.Tr>
          </Table.Thead>
          <Table.Tbody>
            {estimates.data.map((estimate, index) => (
              <Table.Tr key={estimate.id}>
                <Table.Td>{formatDateTime(estimate.receivedAt)}</Table.Td>
                <Table.Td>{estimate.repairer.name}</Table.Td>
                <Table.Td>
                  <Group gap="xs">
                    {formatMoney(estimate.amount)}
                    {index === 0 && (
                      <Badge size="xs" variant="light">
                        Latest
                      </Badge>
                    )}
                  </Group>
                </Table.Td>
                <Table.Td>{estimate.description}</Table.Td>
              </Table.Tr>
            ))}
          </Table.Tbody>
        </Table>
      )}
    </Panel>
  )
}
```

Create `frontend/src/features/claim/ClaimPage.tsx`:

```tsx
import { Alert, Anchor, Button, Center, Grid, Loader, Stack, Text } from '@mantine/core'
import { Link, useParams } from 'react-router'
import { ApiError } from '../../api/client'
import { ClaimHeader } from './ClaimHeader'
import { IncidentPanel, MoneyPanel, PolicyPanel } from './DetailPanels'
import { EstimatesPanel } from './EstimatesPanel'
import { WarningsBanner } from './WarningsBanner'
import { useClaim } from './api'

/** The claim page. The left column follows the review flow; the right keeps the money in view (design.md section 4). */
export function ClaimPage() {
  const claimId = Number(useParams().claimId)
  const validId = Number.isInteger(claimId) && claimId > 0
  const claim = useClaim(claimId, validId)

  if (!validId || (claim.error instanceof ApiError && claim.error.status === 404)) {
    return <ClaimNotFound />
  }
  if (claim.isPending) {
    return (
      <Center py="xl">
        <Loader aria-label="Loading claim" />
      </Center>
    )
  }
  if (claim.isError) {
    return (
      <Alert color="red" title="Couldn't load this claim">
        <Text size="sm" mb="xs">
          {claim.error.message}
        </Text>
        <Button size="xs" onClick={() => void claim.refetch()}>
          Retry
        </Button>
      </Alert>
    )
  }

  const data = claim.data
  return (
    <Stack>
      <ClaimHeader claim={data} />
      <WarningsBanner warnings={data.warnings} />
      <Grid>
        <Grid.Col span={{ base: 12, md: 8 }}>
          <Stack>
            <IncidentPanel claim={data} />
            <PolicyPanel claim={data} />
            <EstimatesPanel claimId={data.id} />
          </Stack>
        </Grid.Col>
        <Grid.Col span={{ base: 12, md: 4 }}>
          <MoneyPanel money={data.money} />
        </Grid.Col>
      </Grid>
    </Stack>
  )
}

function ClaimNotFound() {
  return (
    <Alert color="gray" title="Claim not found">
      <Anchor component={Link} to="/">
        Back to the caseload
      </Anchor>
    </Alert>
  )
}
```

- [ ] **Step 6: Run the tests and confirm they pass**

Run: `cd frontend && npm test`

Expected: `Tests  25 passed (25)`.

- [ ] **Step 7: Add the route**

In `frontend/src/App.tsx`, add the import

```tsx
import { ClaimPage } from './features/claim/ClaimPage'
```

and inside `<Routes>`, after the `/` route, add:

```tsx
          <Route path="/claims/:claimId" element={<ClaimPage />} />
```

- [ ] **Step 8: Type-check, build and lint**

Run: `cd frontend && npm run build && ./node_modules/.bin/oxlint`

Expected: `✓ built in …` and lint exit code 0.

- [ ] **Step 9: Check it in the browser**

```bash
docker compose up -d --wait
(cd backend && ./mvnw spring-boot:run)    # terminal 1
(cd frontend && npm run dev)              # terminal 2
```

Open http://localhost:5173 and follow the demo claim link. Expected on **MC-2026-0012**:
- **Header:** "Under review", with **Request info** and **Decline** enabled and **Approve** disabled. Underneath: "Approve: Record an assessment that accepts liability first".
- **Warnings:** "Latest estimate exceeds the reserve by ₹15,000" (orange) and "Excess applies: ₹5,000" (blue).
- **Money:** Reserve ₹70,000, Outstanding ₹70,000, Potential (worst case) ₹4,95,000, Latest estimate ₹85,000.
- **Repair estimates:** ₹85,000 marked Latest, above ₹62,000.

Also check:
- `/claims/8` shows "Policy was cancelled".
- `/claims/22` shows amounts like "AED 12,500".
- `/claims/999` shows "Claim not found".

Stop both processes.

- [ ] **Step 10: Review, journal, commit**

```bash
git add frontend
git commit -m "Add read-only claim page with warnings, money, estimates and next stages"
```
