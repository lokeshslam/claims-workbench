# Slice 4: Stage Changes and Edit Conflicts — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An adjuster can move a claim through its stages: request info, approve, decline, settle with a payment, close, reopen. Every rule from design.md section 2.4 is enforced. When two adjusters edit the same claim, the second save is refused with "changed by X at Y", and what they typed is kept.

**Architecture:**
- **Shared rule evaluation:** a new `ClaimEvaluator` holds the coverage, exposure and lifecycle evaluation now inside `ClaimQueryService`, so reads and stage changes see identical facts.
- **Stage changes:** `ClaimCommandService.transition` runs in one transaction:
  1. checks the claim version
  2. checks the lifecycle rules and required reason
  3. records a payment when settling
  4. releases the reserve when declining or closing
  5. writes `status_history`
  6. flushes, so Hibernate's own version check catches a concurrent edit inside the same request
- **Frontend:** a stage dialog posts the change, shows a 409 conflict inside the dialog with a Reload button, and keeps the typed input.
- **History:** a history panel lists status changes.

**Tech stack:** as before. **No new dependencies.** The Mantine `Modal`, `Textarea`, `TextInput` and `Timeline`, TanStack `useMutation`/`queryOptions`, Spring's `handleMethodArgumentNotValid` and `ObjectOptimisticLockingFailureException` were all checked against the installed versions before writing this plan.

## Global constraints

- **Version check:** every stage change carries the claim `version` it was based on. A mismatch gives 409 `STALE_VERSION` with `currentVersion`, `changedBy` (name or null) and `changedAt`.
- **Rule refusals are 422:**
  - `ASSESSMENT_REQUIRED`: approving without an accepting assessment.
  - `TRANSITION_NOT_ALLOWED`: not a next stage, or blocked for another reason. The message says why.
  - `REASON_REQUIRED`: declining or reopening without a reason.
  - `PAYMENT_EXCEEDS_OUTSTANDING`.
- **Invalid input is 400 `VALIDATION_FAILED`,** with `errors: [{field, message}]`. That includes bean validation, a payment missing on Settle, a payment sent with any other move, and a payment of zero.
- **Order of checks:** `X-Adjuster-Id` is checked before the body (401 comes before 400), and the version is checked before the rules (a double-submit gives 409).
- **Way of working:** each task adds its journal entry before asking to commit.

## Decisions made in this plan (confirm or change before Task 1)

1. **History lists status changes only.** design.md says "status changes and assessments". Assessments get their own panel in slice 5, where their fields fit better than in a timeline line. Task 3 updates design.md.
2. **The claim response gains `money.payable`:** the suggested settlement amount (approved × liability % − excess, capped at outstanding), from the current assessment. It's null when no assessment accepts liability. The Settle dialog pre-fills it.
3. **No new error codes beyond the design.** A blocked approval gives `ASSESSMENT_REQUIRED`. Every other blocked or impossible move gives `TRANSITION_NOT_ALLOWED`, with the reason as the message. Payment presence problems are `VALIDATION_FAILED`.
4. **The dialog captures the claim version when it opens.** That's the version the adjuster saw when they decided. Even if the page refreshes in the background (on tab focus), a change made meanwhile by someone else is caught.
5. **The conflict message appears inside the dialog,** with "Reload claim". The typed reason and payment stay. After reloading, confirming again is checked against the new state, so a move that's no longer possible is refused with its reason.
6. **A concurrent save that slips between the version check and the database write** also returns 409. JPA's version check (`ObjectOptimisticLockingFailureException`) is mapped to `STALE_VERSION`. This path isn't covered by a test, because the race can't be reproduced reliably in one.
7. **The two-adjuster demo needs a private browser window for the second adjuster.** The chosen adjuster lives in `localStorage`, which all normal tabs share. An alternative is to switch to `sessionStorage` (each tab its own adjuster); say if you prefer that.

---

### Task 1: Payable amount and shared claim evaluation

**Files:**
- Modify: `backend/src/main/java/com/protectyou/workbench/shared/Money.java` (`percent`, `min`)
- Modify: `backend/src/test/java/com/protectyou/workbench/shared/MoneyTest.java`
- Create: `backend/src/main/java/com/protectyou/workbench/assessments/Payable.java`
- Create: `backend/src/test/java/com/protectyou/workbench/assessments/PayableTest.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/assessments/Assessment.java` (map `approvedAmount`, `liabilityPercent`)
- Modify: `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentService.java` (`payable`)
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/StageOption.java` (`blockedCode`)
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimLifecycle.java` (codes, `option`, `requiresReason`)
- Modify: `backend/src/test/java/com/protectyou/workbench/claims/ClaimLifecycleTest.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimEvaluation.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimEvaluator.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimQueryService.java` (use the evaluator)
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimDetailResponse.java` (`money.payable`)
- Modify: `backend/src/test/java/com/protectyou/workbench/TestData.java` (assessment with amounts)
- Modify: `backend/src/test/java/com/protectyou/workbench/claims/ClaimDetailApiTest.java`
- Modify: `contract/openapi.json`, `frontend/src/api/schema.ts` (regenerated), `frontend/src/features/claim/testFixtures.ts` (`payable: null`)

**Interfaces:**
- **Produces:**
  - `Money.percent(int)`: rounds half-up to 2 places.
  - `Money.min(Money)`.
  - `static Money Payable.of(Money approved, int liabilityPercent, Money excess, Money outstanding)`.
  - `AssessmentService.payable(long claimId, Money excess, Money outstanding)`, returning `Optional<Money>`.
  - `StageOption(ClaimStatus to, boolean allowed, String blockedCode, String blockedReason)`.
  - `static Optional<StageOption> ClaimLifecycle.option(from, to, facts)` and `static boolean ClaimLifecycle.requiresReason(from, to)`.
  - `ClaimEvaluator.evaluate(Claim)`, returning `ClaimEvaluation(policy, latestEstimate, warnings, exposure, facts, nextStages, payable)`.
  - Response field `money.payable`: `MoneyResponse | null`.

- [ ] **Step 1: Write the failing unit tests**

Add to `MoneyTest.java` (before the closing brace of the class):

```java
	@Test
	void takesAPercentageRoundingHalfUpToThePaisa() {
		assertThat(Money.of("80000", "INR").percent(50)).isEqualTo(Money.of("40000", "INR"));
		assertThat(Money.of("100.01", "INR").percent(50)).isEqualTo(Money.of("50.01", "INR"));
	}

	@Test
	void picksTheSmallerOfTwoAmounts() {
		assertThat(Money.of("35000", "INR").min(Money.of("60000", "INR"))).isEqualTo(Money.of("35000", "INR"));
		assertThat(Money.of("60000", "INR").min(Money.of("35000", "INR"))).isEqualTo(Money.of("35000", "INR"));
		assertThatThrownBy(() -> Money.of("1", "INR").min(Money.of("1", "SGD")))
				.isInstanceOf(CurrencyMismatchException.class);
	}
```

Create `backend/src/test/java/com/protectyou/workbench/assessments/PayableTest.java`:

```java
package com.protectyou.workbench.assessments;

import org.junit.jupiter.api.Test;

import com.protectyou.workbench.shared.Money;

import static org.assertj.core.api.Assertions.assertThat;

class PayableTest {

	@Test
	void paysTheApprovedAmountLessTheExcess() {
		assertThat(Payable.of(inr("60000"), 100, inr("5000"), inr("100000"))).isEqualTo(inr("55000"));
	}

	@Test
	void appliesAPartialLiabilityShareBeforeTheExcess() {
		assertThat(Payable.of(inr("80000"), 50, inr("5000"), inr("100000"))).isEqualTo(inr("35000"));
	}

	@Test
	void neverGoesBelowZero() {
		assertThat(Payable.of(inr("3000"), 100, inr("5000"), inr("100000"))).isEqualTo(Money.zero("INR"));
	}

	@Test
	void neverExceedsWhatIsOutstanding() {
		assertThat(Payable.of(inr("60000"), 100, inr("0"), inr("42500"))).isEqualTo(inr("42500"));
	}

	private static Money inr(String amount) {
		return Money.of(amount, "INR");
	}
}
```

In `ClaimLifecycleTest.java`, add these assertions:
- In `blocksApprovalUntilAnAssessmentAcceptsLiability`: `assertThat(approve.blockedCode()).isEqualTo("ASSESSMENT_REQUIRED");`
- In `blocksApprovalWithoutAReserve`: `assertThat(approve.blockedCode()).isEqualTo("TRANSITION_NOT_ALLOWED");`
- In `allowsApprovalWhenBothAreInPlace`: `assertThat(approve.blockedCode()).isNull();`
- In `blocksSettlementWhenNothingIsOutstanding`: `assertThat(settle.blockedCode()).isEqualTo("TRANSITION_NOT_ALLOWED");`

and add this test:

```java
	@Test
	void requiresAReasonToDeclineOrReopen() {
		assertThat(ClaimLifecycle.requiresReason(UNDER_REVIEW, DECLINED)).isTrue();
		assertThat(ClaimLifecycle.requiresReason(CLOSED, UNDER_REVIEW)).isTrue();
		assertThat(ClaimLifecycle.requiresReason(OPEN, UNDER_REVIEW)).isFalse();
		assertThat(ClaimLifecycle.requiresReason(UNDER_REVIEW, APPROVED)).isFalse();
	}
```

- [ ] **Step 2: Run them and confirm they fail**

Run: `cd backend && ./mvnw -q test -Dtest='MoneyTest,PayableTest,ClaimLifecycleTest'`

Expected: compilation fails with `cannot find symbol` for `percent`, `min`, `Payable`, `blockedCode` and `requiresReason`.

- [ ] **Step 3: Implement `Money.percent`, `Money.min` and `Payable`**

Add to `Money.java`, after `atLeastZero()`:

```java
	/** This amount × percent / 100, rounded half-up to two places. The only place Money rounds, and it says so. */
	public Money percent(int percent) {
		return new Money(amount.multiply(BigDecimal.valueOf(percent)).divide(BigDecimal.valueOf(100), 2,
				RoundingMode.HALF_UP), currency);
	}

	public Money min(Money other) {
		requireSameCurrency(other);
		return amount.compareTo(other.amount) <= 0 ? this : other;
	}
```

Create `backend/src/main/java/com/protectyou/workbench/assessments/Payable.java`:

```java
package com.protectyou.workbench.assessments;

import com.protectyou.workbench.shared.Money;

/**
 * What to pay on settlement (design.md section 2.5): approved amount × liability % − excess,
 * never below zero and never more than outstanding.
 */
public final class Payable {

	private Payable() {
	}

	public static Money of(Money approved, int liabilityPercent, Money excess, Money outstanding) {
		return approved.percent(liabilityPercent).minus(excess).atLeastZero().min(outstanding);
	}
}
```

- [ ] **Step 4: Add blocked codes and helpers to the lifecycle**

Replace `StageOption.java`:

```java
package com.protectyou.workbench.claims;

/**
 * A stage the claim could move to next. When blocked, blockedCode is the API error code a move would get
 * and blockedReason explains it to the adjuster; both are null when allowed.
 */
public record StageOption(ClaimStatus to, boolean allowed, String blockedCode, String blockedReason) {

	static StageOption allowed(ClaimStatus to) {
		return new StageOption(to, true, null, null);
	}

	static StageOption blocked(ClaimStatus to, String code, String reason) {
		return new StageOption(to, false, code, reason);
	}
}
```

In `ClaimLifecycle.java`:
- Add `import java.util.Optional;`.
- Replace the body of `option(ClaimStatus to, LifecycleFacts facts)` with:

```java
		if (to == APPROVED && !facts.hasApprovingAssessment()) {
			return StageOption.blocked(to, "ASSESSMENT_REQUIRED", "Record an assessment that accepts liability first");
		}
		if (to == APPROVED && !facts.reserveAboveZero()) {
			return StageOption.blocked(to, "TRANSITION_NOT_ALLOWED", "Set a reserve above zero first");
		}
		if (to == SETTLED && !facts.hasOutstanding()) {
			return StageOption.blocked(to, "TRANSITION_NOT_ALLOWED", "Nothing is outstanding to pay");
		}
		return StageOption.allowed(to);
```

- Add these public methods after `options(...)`:

```java
	/** The option for moving from one stage to another, or empty when it isn't a next stage at all. */
	public static Optional<StageOption> option(ClaimStatus from, ClaimStatus to, LifecycleFacts facts) {
		return options(from, facts).stream().filter(option -> option.to() == to).findFirst();
	}

	/** Declining and reopening need a written reason (design.md section 2.4). */
	public static boolean requiresReason(ClaimStatus from, ClaimStatus to) {
		return to == DECLINED || (from == CLOSED && to == UNDER_REVIEW);
	}
```

- [ ] **Step 5: Run the unit tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest='MoneyTest,PayableTest,ClaimLifecycleTest'`

Expected: `Tests run: 21, Failures: 0, Errors: 0` (Money 10, Payable 4, Lifecycle 7).

- [ ] **Step 6: Write the failing payable API test**

In `TestData.java`, replace the `assessment` method with:

```java
	/** An assessment with the given liability (ACCEPT, PARTIAL or DECLINE) and no approved amount. */
	public void assessment(long claimId, String liability, long adjusterId) {
		assessment(claimId, liability, "DECLINE".equals(liability) ? 0 : 100, "0.00", adjusterId);
	}

	public void assessment(long claimId, String liability, int liabilityPercent, String approvedAmount, long adjusterId) {
		jdbc.update("""
				insert into assessment (claim_id, liability, liability_percent, approved_amount, reserve_amount,
				                        created_by, created_at)
				values (?, ?, ?, ?::numeric, 0, ?, now())""",
				claimId, liability, liabilityPercent, approvedAmount, adjusterId);
	}
```

In `ClaimDetailApiTest.java`, add:

```java
	@Test
	void suggestsWhatToPayFromTheCurrentAssessment() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).status("APPROVED").reserve("60000.00"));
		data.assessment(claimId, "ACCEPT", 100, "60000.00", adjusterId);

		getClaim(claimId).andExpect(jsonPath("$.money.payable.amount").value("55000.00"));
	}
```

and in `hasNoRepairerOrEstimateForATheftWithoutOne`, add `.andExpect(jsonPath("$.money.payable").value(nullValue()))`.

Run: `cd backend && ./mvnw -q test -Dtest=ClaimDetailApiTest`

Expected: FAIL with `No value at JSON path "$.money.payable.amount"`.

- [ ] **Step 7: Map the assessment amounts and add `payable`**

In `Assessment.java`, add `import java.math.BigDecimal;` and these fields after `liability`:

```java
	private int liabilityPercent;

	private BigDecimal approvedAmount;
```

and these getters:

```java
	int getLiabilityPercent() {
		return liabilityPercent;
	}

	BigDecimal getApprovedAmount() {
		return approvedAmount;
	}
```

In `AssessmentService.java`, add `import java.util.Optional;` and `import com.protectyou.workbench.shared.Money;`, then add:

```java
	/** What to pay on settlement, from the current assessment; empty when no assessment accepts liability. */
	@Transactional(readOnly = true)
	public Optional<Money> payable(long claimId, Money excess, Money outstanding) {
		return assessments.findFirstByClaimIdOrderByCreatedAtDescIdDesc(claimId)
				.filter(assessment -> assessment.getLiability() != Liability.DECLINE)
				.map(assessment -> Payable.of(new Money(assessment.getApprovedAmount(), excess.currency()),
						assessment.getLiabilityPercent(), excess, outstanding));
	}
```

- [ ] **Step 8: Extract the shared evaluation**

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimEvaluation.java`:

```java
package com.protectyou.workbench.claims;

import java.util.List;

import com.protectyou.workbench.assessments.Exposure;
import com.protectyou.workbench.policies.PolicySummary;
import com.protectyou.workbench.policies.Warning;
import com.protectyou.workbench.shared.Money;

/** The rules applied to one claim. latestEstimate and payable are null when there is none. */
record ClaimEvaluation(
		PolicySummary policy,
		Money latestEstimate,
		List<Warning> warnings,
		Exposure exposure,
		LifecycleFacts facts,
		List<StageOption> nextStages,
		Money payable) {
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimEvaluator.java`:

```java
package com.protectyou.workbench.claims;

import java.util.List;

import org.springframework.stereotype.Component;

import com.protectyou.workbench.assessments.AssessmentService;
import com.protectyou.workbench.assessments.Exposure;
import com.protectyou.workbench.policies.CoverageChecker;
import com.protectyou.workbench.policies.CoverageFacts;
import com.protectyou.workbench.policies.PolicyService;
import com.protectyou.workbench.policies.PolicySummary;
import com.protectyou.workbench.policies.Warning;
import com.protectyou.workbench.shared.Money;

/**
 * Applies the coverage, exposure and lifecycle rules to a claim. Reads and stage changes both use this,
 * so the stages the page offers are exactly the ones a move is checked against.
 */
@Component
class ClaimEvaluator {

	private final RepairEstimateRepository repairEstimates;
	private final PolicyService policies;
	private final AssessmentService assessments;

	ClaimEvaluator(RepairEstimateRepository repairEstimates, PolicyService policies, AssessmentService assessments) {
		this.repairEstimates = repairEstimates;
		this.policies = policies;
		this.assessments = assessments;
	}

	ClaimEvaluation evaluate(Claim claim) {
		ClaimStatus status = claim.getStatus();
		PolicySummary policy = policies.summary(claim.getPolicyId());
		Money latestEstimate = repairEstimates.findFirstByClaimIdOrderByReceivedAtDescIdDesc(claim.getId())
				.map(estimate -> estimate.amountIn(claim.getCurrency()))
				.orElse(null);

		List<Warning> warnings = CoverageChecker.check(new CoverageFacts(policy.status(), policy.startDate(),
				policy.endDate(), policy.coverType(), policy.limit(), policy.excess(), claim.getIncidentDate(),
				claim.getLossType(), latestEstimate, claim.reserve(), status.isBeforeDecision()));
		Exposure exposure = Exposure.of(claim.reserve(), claim.paid(), policy.limit(), policy.excess(),
				status.isDeclinedOrClosed());
		Money zero = Money.zero(claim.getCurrency());
		LifecycleFacts facts = new LifecycleFacts(
				assessments.hasApprovingAssessment(claim.getId()),
				claim.reserve().isGreaterThan(zero),
				exposure.outstanding().isGreaterThan(zero));
		Money payable = assessments.payable(claim.getId(), policy.excess(), exposure.outstanding()).orElse(null);

		return new ClaimEvaluation(policy, latestEstimate, warnings, exposure, facts,
				ClaimLifecycle.options(status, facts), payable);
	}
}
```

In `ClaimDetailResponse.java`, change `MoneySummaryResponse` to:

```java
	public record MoneySummaryResponse(
			MoneyResponse reserve,
			MoneyResponse paid,
			MoneyResponse outstanding,
			MoneyResponse potential,
			@Schema(nullable = true) MoneyResponse latestEstimate,
			@Schema(nullable = true) MoneyResponse payable) {
	}
```

In `ClaimQueryService.java`:
- Replace the constructor fields `repairEstimates`, `policies` and `assessments` with `private final RepairEstimateRepository repairEstimates;` (still needed by `estimates`) and `private final ClaimEvaluator evaluator;`.
- Remove the policies and assessments constructor parameters, and add `ClaimEvaluator evaluator`.
- Replace the body of `detail(long claimId)` with:

```java
		Claim claim = find(claimId);
		ClaimEvaluation evaluation = evaluator.evaluate(claim);
		Exposure exposure = evaluation.exposure();

		return new ClaimDetailResponse(
				claim.getId(), claim.getNumber(), claim.getType(), claim.getStatus(), claim.getMarket(),
				claim.getCurrency(), claim.getVersion(), claim.getReportedAt(),
				adjuster(claim.getAssignedAdjusterId()),
				claim.getRepairerId() == null ? null : repairer(claim.getRepairerId()),
				new ClaimantResponse(claim.getClaimantName(), claim.getClaimantPhone(), claim.getClaimantEmail()),
				new IncidentResponse(claim.getIncidentDate(), claim.getIncidentLocation(), claim.getLossType(),
						claim.getIncidentDescription()),
				PolicyResponse.from(evaluation.policy()),
				new MoneySummaryResponse(MoneyResponse.of(exposure.reserve()), MoneyResponse.of(exposure.paid()),
						MoneyResponse.of(exposure.outstanding()), MoneyResponse.of(exposure.potential()),
						MoneyResponse.ofNullable(evaluation.latestEstimate()),
						MoneyResponse.ofNullable(evaluation.payable())),
				evaluation.warnings().stream().map(WarningResponse::from).toList(),
				evaluation.nextStages().stream().map(StageOptionResponse::from).toList());
```

- Remove the imports that are no longer used: `AssessmentService`, `CoverageChecker`, `CoverageFacts`, `PolicyService`, `PolicySummary`, `Warning` and `Money`.

The new constructor is:

```java
	ClaimQueryService(ClaimRepository claims, RepairEstimateRepository repairEstimates, ClaimEvaluator evaluator,
			AdjusterRepository adjusters, RepairerRepository repairers) {
		this.claims = claims;
		this.repairEstimates = repairEstimates;
		this.evaluator = evaluator;
		this.adjusters = adjusters;
		this.repairers = repairers;
	}
```

- [ ] **Step 9: Run the claim tests and the sample-data check**

Run: `cd backend && ./mvnw -q test -Dtest='ClaimDetailApiTest,SampleDataTest'`

Expected: `Tests run: 15, Failures: 0, Errors: 0`.

- [ ] **Step 10: Update the contract and frontend types**

```bash
cd backend && ./mvnw -q test -Dtest=OpenApiContractTest -Dcontract.update=true
cd ../frontend && npm run gen:api
```

In `frontend/src/features/claim/testFixtures.ts`, add `payable: null,` after `latestEstimate: inr('85000.00'),` in `demoClaim.money`.

Run: `cd frontend && npm test && npm run build`

Expected: `Tests  25 passed (25)` and `✓ built in …`. A missing `payable` in the fixture would fail the type check, which is the generated types doing their job.

- [ ] **Step 11: Full backend suite, journal entry, review, commit**

Run: `cd backend && ./mvnw verify`. Expected: `Tests run: 63, Failures: 0, Errors: 0`.

Add the task's journal entry, then:

```bash
git add backend contract frontend JOURNAL.md
git commit -m "Add payable amount and share claim rule evaluation between reads and writes"
```

---

### Task 2: Stage change endpoint

**Files:**
- Create: `backend/src/main/java/com/protectyou/workbench/shared/ClockConfig.java`
- Create: `backend/src/main/java/com/protectyou/workbench/shared/error/RuleViolationException.java`
- Create: `backend/src/main/java/com/protectyou/workbench/shared/error/ValidationFailedException.java`
- Create: `backend/src/main/java/com/protectyou/workbench/shared/error/StaleVersionException.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/shared/error/ApiExceptionHandler.java` (bean-validation errors, concurrent save)
- Create: `backend/src/main/java/com/protectyou/workbench/assessments/Payment.java`
- Create: `backend/src/main/java/com/protectyou/workbench/assessments/PaymentRepository.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentService.java` (`recordPayment`)
- Create: `backend/src/main/java/com/protectyou/workbench/claims/StatusHistory.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/StatusHistoryRepository.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/TransitionRequest.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimCommandService.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/Claim.java` (mutators, `getUpdatedBy`, `getUpdatedAt`)
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimController.java` (`POST /{claimId}/transitions`)
- Modify: `backend/src/test/java/com/protectyou/workbench/TestData.java` (`ClaimSpec.updatedBy`)
- Create: `backend/src/test/java/com/protectyou/workbench/claims/ClaimTransitionApiTest.java`
- Modify: `contract/openapi.json`, `frontend/src/api/schema.ts` (regenerated)

**Interfaces:**
- **Consumes:** `ClaimEvaluator`, `ClaimLifecycle.option` and `requiresReason` (Task 1).
- **Produces:**
  - `POST /api/v1/claims/{claimId}/transitions`. Body `TransitionRequest {to, reason|null, payment: {amount: string, payee}|null, version}`. Returns the updated `ClaimDetailResponse`.
  - Error classes `RuleViolationException(code, message)` (422), `ValidationFailedException(field, message)` (400) and `StaleVersionException(currentVersion, changedBy, changedAt)` (409).
  - `AssessmentService.recordPayment(claimId, Money, payee, adjusterId, Instant)`.
  - A `Clock` bean.

- [ ] **Step 1: Let tests record who last changed a claim**

In `TestData.java`, add to `ClaimSpec` the field `private Long updatedBy;` and the method:

```java
		public ClaimSpec updatedBy(long adjusterId) {
			updatedBy = adjusterId;
			return this;
		}
```

In `insert(ClaimSpec spec)`, change the claim insert to also set `updated_by`. The column list gains `updated_by` after `paid_amount`, the values gain one more `?` after `?::numeric, ?::numeric`, and the arguments gain `spec.updatedBy` after `spec.paid`:

```java
		return jdbc.queryForObject("""
				insert into claim (number, type, status, market, currency, policy_id, assigned_adjuster_id, repairer_id,
				                   claimant_name, incident_date, incident_location, loss_type, incident_description,
				                   reported_at, reserve_amount, paid_amount, updated_by)
				values (?, 'MOTOR', ?, 'IN_NORTH', ?, ?, ?, ?, 'Test Claimant', ?::date, 'Test Road', ?, 'Test incident',
				        now(), ?::numeric, ?::numeric, ?)
				returning id""", Long.class,
				"MC-TEST-" + n, spec.status, spec.currency, policyId, spec.adjusterId, spec.repairerId,
				spec.incidentDate, spec.lossType, spec.reserve, spec.paid, spec.updatedBy);
```

- [ ] **Step 2: Write the failing API tests**

Create `backend/src/test/java/com/protectyou/workbench/claims/ClaimTransitionApiTest.java`:

```java
package com.protectyou.workbench.claims;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.protectyou.workbench.IntegrationTest;
import com.protectyou.workbench.TestData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ClaimTransitionApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	@Autowired
	JdbcTemplate jdbc;

	long adjusterId;
	long otherAdjusterId;

	@BeforeEach
	void setUp() {
		adjusterId = data.adjuster("Ananya Test");
		otherAdjusterId = data.adjuster("Vikram Test");
	}

	@Test
	void movesTheClaimAndRecordsWhoDidIt() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));

		move(claimId, body("AWAITING_INFO", 0))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("AWAITING_INFO"))
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.nextStages[*].to").value(contains("UNDER_REVIEW")));

		Map<String, Object> history = jdbc.queryForMap(
				"select from_status, to_status, changed_by from status_history where claim_id = ?", claimId);
		assertThat(history).containsEntry("from_status", "UNDER_REVIEW")
				.containsEntry("to_status", "AWAITING_INFO")
				.containsEntry("changed_by", adjusterId);
	}

	@Test
	void refusesAChangeBasedOnAnOldVersion() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).updatedBy(otherAdjusterId));

		move(claimId, body("AWAITING_INFO", 3))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("STALE_VERSION"))
				.andExpect(jsonPath("$.currentVersion").value(0))
				.andExpect(jsonPath("$.changedBy").value("Vikram Test"))
				.andExpect(jsonPath("$.changedAt").isNotEmpty());
	}

	@Test
	void refusesTheSameChangeSentTwice() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));

		move(claimId, body("AWAITING_INFO", 0)).andExpect(status().isOk());
		move(claimId, body("AWAITING_INFO", 0))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.changedBy").value("Ananya Test"));
	}

	@Test
	void refusesAMoveThatIsNotANextStage() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));

		move(claimId, body("SETTLED", 0))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("TRANSITION_NOT_ALLOWED"))
				.andExpect(jsonPath("$.detail").value("A claim that is under review can't move to settled"));
	}

	@Test
	void requiresAnAssessmentBeforeApproval() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));

		move(claimId, body("APPROVED", 0))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("ASSESSMENT_REQUIRED"))
				.andExpect(jsonPath("$.detail").value("Record an assessment that accepts liability first"));
	}

	@Test
	void requiresAReasonToDecline() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));

		move(claimId, body("DECLINED", 0))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("REASON_REQUIRED"));
	}

	@Test
	void releasesTheReserveWhenDeclined() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));

		move(claimId, bodyWithReason("DECLINED", "Own damage is not covered", 0))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DECLINED"))
				.andExpect(jsonPath("$.money.reserve.amount").value("0.00"))
				.andExpect(jsonPath("$.money.outstanding.amount").value("0.00"));

		assertThat(jdbc.queryForObject("select reason from status_history where claim_id = ?", String.class, claimId))
				.isEqualTo("Own damage is not covered");
	}

	@Test
	void requiresAReasonToReopen() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).status("CLOSED").reserve("0.00"));

		move(claimId, body("UNDER_REVIEW", 0))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("REASON_REQUIRED"));
	}

	@Test
	void settlesWithAPayment() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).status("APPROVED").reserve("60000.00"));

		move(claimId, settleBody("60000.00", 0))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SETTLED"))
				.andExpect(jsonPath("$.money.paid.amount").value("60000.00"))
				.andExpect(jsonPath("$.money.outstanding.amount").value("0.00"));

		assertThat(jdbc.queryForObject("select count(*) from payment where claim_id = ?", Integer.class, claimId))
				.isEqualTo(1);
	}

	@Test
	void refusesToPayMoreThanIsOutstanding() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).status("APPROVED").reserve("60000.00"));

		move(claimId, settleBody("60000.01", 0))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PAYMENT_EXCEEDS_OUTSTANDING"));
	}

	@Test
	void needsAPaymentToSettle() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).status("APPROVED").reserve("60000.00"));

		move(claimId, body("SETTLED", 0))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors[0].field").value("payment"))
				.andExpect(jsonPath("$.errors[0].message").value("Required when settling"));
	}

	@Test
	void releasesWhatIsLeftOfTheReserveWhenClosed() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).status("SETTLED").reserve("60000.00").paid("42500.00"));

		move(claimId, body("CLOSED", 0))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.money.reserve.amount").value("42500.00"))
				.andExpect(jsonPath("$.money.outstanding.amount").value("0.00"));
	}

	@Test
	void reportsInvalidFields() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));

		move(claimId, """
				{"to": "AWAITING_INFO"}""")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors[0].field").value("version"));
	}

	private ResultActions move(long claimId, String json) throws Exception {
		return mockMvc.perform(post("/api/v1/claims/{id}/transitions", claimId)
				.header("X-Adjuster-Id", adjusterId)
				.contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	private static String body(String to, long version) {
		return """
				{"to": "%s", "reason": null, "payment": null, "version": %d}""".formatted(to, version);
	}

	private static String bodyWithReason(String to, String reason, long version) {
		return """
				{"to": "%s", "reason": "%s", "payment": null, "version": %d}""".formatted(to, reason, version);
	}

	private static String settleBody(String amount, long version) {
		return """
				{"to": "SETTLED", "reason": null,
				 "payment": {"amount": "%s", "payee": "Sharma Test Works"}, "version": %d}""".formatted(amount, version);
	}
}
```

- [ ] **Step 3: Run them and confirm they fail**

Run: `cd backend && ./mvnw -q test -Dtest=ClaimTransitionApiTest`

Expected: FAIL. All 13 tests fail. With no POST handler, Spring answers 405 (`Status expected:<200> but was:<405>` and similar).

- [ ] **Step 4: Error types, clock and handler additions**

Create `backend/src/main/java/com/protectyou/workbench/shared/ClockConfig.java`:

```java
package com.protectyou.workbench.shared;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** One clock for "now", so timestamps are consistent and replaceable in tests. */
@Configuration
class ClockConfig {

	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/shared/error/RuleViolationException.java`:

```java
package com.protectyou.workbench.shared.error;

import org.springframework.http.HttpStatus;

/** A business rule refused the request (422). The code says which rule; the message explains it to the adjuster. */
public final class RuleViolationException extends ApiException {

	private final String code;

	public RuleViolationException(String code, String message) {
		super(message);
		this.code = code;
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.UNPROCESSABLE_CONTENT;
	}

	@Override
	public String code() {
		return code;
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/shared/error/ValidationFailedException.java`:

```java
package com.protectyou.workbench.shared.error;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;

/** Invalid input found by code rather than by annotations. Same body shape as bean-validation errors. */
public final class ValidationFailedException extends ApiException {

	private final String field;
	private final String fieldMessage;

	public ValidationFailedException(String field, String fieldMessage) {
		super("The request has invalid fields");
		this.field = field;
		this.fieldMessage = fieldMessage;
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.BAD_REQUEST;
	}

	@Override
	public String code() {
		return "VALIDATION_FAILED";
	}

	@Override
	public Map<String, Object> properties() {
		return Map.of("errors", List.of(Map.of("field", field, "message", fieldMessage)));
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/shared/error/StaleVersionException.java`:

```java
package com.protectyou.workbench.shared.error;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;

/** The change was based on an older version of the record (ADR 0015). Says who changed it and when. */
public final class StaleVersionException extends ApiException {

	private final long currentVersion;
	private final String changedBy;
	private final Instant changedAt;

	public StaleVersionException(long currentVersion, String changedBy, Instant changedAt) {
		super("This claim was changed since you opened it");
		this.currentVersion = currentVersion;
		this.changedBy = changedBy;
		this.changedAt = changedAt;
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.CONFLICT;
	}

	@Override
	public String code() {
		return "STALE_VERSION";
	}

	@Override
	public Map<String, Object> properties() {
		Map<String, Object> properties = new LinkedHashMap<>();   // allows null: changedBy may be unknown
		properties.put("currentVersion", currentVersion);
		properties.put("changedBy", changedBy);
		properties.put("changedAt", changedAt);
		return properties;
	}
}
```

In `ApiExceptionHandler.java`, add these imports:

```java
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;

import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
```

and these methods inside the class:

```java
	/** Bean-validation failures: 400 VALIDATION_FAILED with one entry per invalid field, sorted by field. */
	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "The request has invalid fields");
		problem.setProperty("code", "VALIDATION_FAILED");
		problem.setProperty("errors", ex.getBindingResult().getFieldErrors().stream()
				.sorted(Comparator.comparing(FieldError::getField))
				.map(error -> Map.of("field", error.getField(),
						"message", Objects.requireNonNullElse(error.getDefaultMessage(), "is invalid")))
				.toList());
		return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
	}

	/** Someone saved between our version check and our write; JPA's own version check caught it. */
	@ExceptionHandler(ObjectOptimisticLockingFailureException.class)
	ResponseEntity<ProblemDetail> handleConcurrentSave(ObjectOptimisticLockingFailureException ex) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"This claim was changed by someone else while you were saving it. Reload it and try again.");
		problem.setProperty("code", "STALE_VERSION");
		return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
	}
```

- [ ] **Step 5: Payments and status history**

Create `backend/src/main/java/com/protectyou/workbench/assessments/Payment.java`:

```java
package com.protectyou.workbench.assessments;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "payment")
class Payment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long claimId;

	private BigDecimal amount;

	private String payee;

	private Instant paidAt;

	private Long createdBy;

	protected Payment() {
	}

	Payment(long claimId, BigDecimal amount, String payee, Instant paidAt, long createdBy) {
		this.claimId = claimId;
		this.amount = amount;
		this.payee = payee;
		this.paidAt = paidAt;
		this.createdBy = createdBy;
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/assessments/PaymentRepository.java`:

```java
package com.protectyou.workbench.assessments;

import org.springframework.data.jpa.repository.JpaRepository;

interface PaymentRepository extends JpaRepository<Payment, Long> {
}
```

In `AssessmentService.java`, add `import java.time.Instant;`, add `PaymentRepository payments` as a field and constructor parameter, and add:

```java
	/** Records a settlement payment. Runs inside the caller's transaction, with the stage change. */
	@Transactional
	public void recordPayment(long claimId, Money amount, String payee, long adjusterId, Instant at) {
		payments.save(new Payment(claimId, amount.amount(), payee, at, adjusterId));
	}
```

The constructor becomes:

```java
	AssessmentService(AssessmentRepository assessments, PaymentRepository payments) {
		this.assessments = assessments;
		this.payments = payments;
	}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/StatusHistory.java`:

```java
package com.protectyou.workbench.claims;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One stage change. fromStatus is null for the registration entry; changedBy is null for system entries. */
@Entity
@Table(name = "status_history")
public class StatusHistory {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long claimId;

	@Enumerated(EnumType.STRING)
	private ClaimStatus fromStatus;

	@Enumerated(EnumType.STRING)
	private ClaimStatus toStatus;

	private String reason;

	private Long changedBy;

	private Instant changedAt;

	protected StatusHistory() {
	}

	StatusHistory(long claimId, ClaimStatus fromStatus, ClaimStatus toStatus, String reason, long changedBy,
			Instant changedAt) {
		this.claimId = claimId;
		this.fromStatus = fromStatus;
		this.toStatus = toStatus;
		this.reason = reason;
		this.changedBy = changedBy;
		this.changedAt = changedAt;
	}

	public Long getId() {
		return id;
	}

	public ClaimStatus getFromStatus() {
		return fromStatus;
	}

	public ClaimStatus getToStatus() {
		return toStatus;
	}

	public String getReason() {
		return reason;
	}

	public Long getChangedBy() {
		return changedBy;
	}

	public Instant getChangedAt() {
		return changedAt;
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/StatusHistoryRepository.java`:

```java
package com.protectyou.workbench.claims;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

interface StatusHistoryRepository extends JpaRepository<StatusHistory, Long> {

	List<StatusHistory> findByClaimIdOrderByChangedAtDescIdDesc(Long claimId);
}
```

- [ ] **Step 6: Claim mutators**

In `Claim.java`, add after `paid()`:

```java
	/** Records a stage change. The caller has already checked it against ClaimLifecycle. */
	void moveTo(ClaimStatus to, long adjusterId, Instant at) {
		status = to;
		updatedBy = adjusterId;
		updatedAt = at;
	}

	/** Releases the unpaid part of the reserve (Declined, Closed), so outstanding becomes zero. */
	void releaseReserve() {
		reserveAmount = paidAmount;
	}

	void addPayment(Money amount) {
		paidAmount = paid().plus(amount).amount();
	}
```

and these getters at the end:

```java
	public Long getUpdatedBy() {
		return updatedBy;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
```

- [ ] **Step 7: Request, command service and endpoint**

Create `backend/src/main/java/com/protectyou/workbench/claims/TransitionRequest.java`:

```java
package com.protectyou.workbench.claims;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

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
			@NotBlank @Pattern(regexp = "\\d{1,12}(\\.\\d{1,2})?", message = "must be an amount like 1500 or 1500.50")
			String amount,
			@NotBlank @Size(max = 200) String payee) {
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimCommandService.java`:

```java
package com.protectyou.workbench.claims;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.assessments.AssessmentService;
import com.protectyou.workbench.claims.TransitionRequest.PaymentRequest;
import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.adjuster.Adjuster;
import com.protectyou.workbench.shared.adjuster.AdjusterRepository;
import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;
import com.protectyou.workbench.shared.error.NotFoundException;
import com.protectyou.workbench.shared.error.RuleViolationException;
import com.protectyou.workbench.shared.error.StaleVersionException;
import com.protectyou.workbench.shared.error.ValidationFailedException;

/**
 * Changes to claims. Each method is one transaction: either every write happens or none does.
 * Checks run in this order: version (409), lifecycle rules (422), required reason (422), payment (400/422).
 */
@Service
@Transactional
public class ClaimCommandService {

	private final ClaimRepository claims;
	private final StatusHistoryRepository history;
	private final ClaimEvaluator evaluator;
	private final AssessmentService assessments;
	private final AdjusterRepository adjusters;
	private final ClaimQueryService queries;
	private final Clock clock;

	ClaimCommandService(ClaimRepository claims, StatusHistoryRepository history, ClaimEvaluator evaluator,
			AssessmentService assessments, AdjusterRepository adjusters, ClaimQueryService queries, Clock clock) {
		this.claims = claims;
		this.history = history;
		this.evaluator = evaluator;
		this.assessments = assessments;
		this.adjusters = adjusters;
		this.queries = queries;
		this.clock = clock;
	}

	public ClaimDetailResponse transition(long claimId, TransitionRequest request, CurrentAdjuster adjuster) {
		Claim claim = claims.findById(claimId).orElseThrow(() -> new NotFoundException("claim", claimId));
		if (claim.getVersion() != request.version()) {
			throw new StaleVersionException(claim.getVersion(), nameOf(claim.getUpdatedBy()), claim.getUpdatedAt());
		}

		ClaimStatus from = claim.getStatus();
		ClaimStatus to = request.to();
		ClaimEvaluation evaluation = evaluator.evaluate(claim);
		StageOption option = ClaimLifecycle.option(from, to, evaluation.facts())
				.orElseThrow(() -> new RuleViolationException("TRANSITION_NOT_ALLOWED",
						"A claim that is " + describe(from) + " can't move to " + describe(to)));
		if (!option.allowed()) {
			throw new RuleViolationException(option.blockedCode(), option.blockedReason());
		}
		String reason = request.reason() == null || request.reason().isBlank() ? null : request.reason().strip();
		if (reason == null && ClaimLifecycle.requiresReason(from, to)) {
			throw new RuleViolationException("REASON_REQUIRED", "Give a reason for this change");
		}

		Instant now = clock.instant();
		if (to == ClaimStatus.SETTLED) {
			settle(claim, request.payment(), evaluation.exposure().outstanding(), adjuster, now);
		}
		else if (request.payment() != null) {
			throw new ValidationFailedException("payment", "Only allowed when settling");
		}

		claim.moveTo(to, adjuster.id(), now);
		if (to.isDeclinedOrClosed()) {
			claim.releaseReserve();
		}
		history.save(new StatusHistory(claimId, from, to, reason, adjuster.id(), now));
		// Write now: Hibernate's version check then turns a save racing ours into a 409 for this request.
		claims.flush();
		return queries.detail(claimId);
	}

	private void settle(Claim claim, PaymentRequest payment, Money outstanding, CurrentAdjuster adjuster, Instant now) {
		if (payment == null) {
			throw new ValidationFailedException("payment", "Required when settling");
		}
		Money amount = new Money(new BigDecimal(payment.amount()), claim.getCurrency());
		if (!amount.isGreaterThan(Money.zero(claim.getCurrency()))) {
			throw new ValidationFailedException("payment.amount", "Must be above zero");
		}
		if (amount.isGreaterThan(outstanding)) {
			throw new RuleViolationException("PAYMENT_EXCEEDS_OUTSTANDING", "The payment is more than the outstanding "
					+ outstanding.amount().toPlainString() + " " + outstanding.currency());
		}
		assessments.recordPayment(claim.getId(), amount, payment.payee().strip(), adjuster.id(), now);
		claim.addPayment(amount);
	}

	private String nameOf(Long adjusterId) {
		return adjusterId == null ? null : adjusters.findById(adjusterId).map(Adjuster::getName).orElse(null);
	}

	private static String describe(ClaimStatus status) {
		return status.name().toLowerCase(Locale.ROOT).replace('_', ' ');
	}
}
```

In `ClaimController.java`, add the imports:

```java
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
```

and a `ClaimCommandService commands` field and constructor parameter. The constructor becomes `ClaimController(ClaimQueryService queries, ClaimCommandService commands)`. Then add:

```java
	/** CurrentAdjuster comes before the body, so a missing header is 401 even when the body is also invalid. */
	@PostMapping("/{claimId}/transitions")
	ClaimDetailResponse moveClaim(@PathVariable long claimId, CurrentAdjuster adjuster,
			@Valid @RequestBody TransitionRequest request) {
		return commands.transition(claimId, request, adjuster);
	}
```

- [ ] **Step 8: Run the tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest=ClaimTransitionApiTest`

Expected: `Tests run: 13, Failures: 0, Errors: 0`.

- [ ] **Step 9: Contract, full suite, journal, review, commit**

```bash
cd backend && ./mvnw -q test -Dtest=OpenApiContractTest          # expect FAIL: new endpoint
./mvnw -q test -Dtest=OpenApiContractTest -Dcontract.update=true
cd ../frontend && npm run gen:api && npm run build
cd ../backend && ./mvnw verify
```

Expected:
- The backend suite reports `Tests run: 76, Failures: 0, Errors: 0`.
- The frontend builds.
- `schema.ts` contains `TransitionRequest` with `reason: string | null` and `payment: components["schemas"]["PaymentRequest"] | null`.

Add the task's journal entry, then:

```bash
git add backend contract frontend/src/api/schema.ts JOURNAL.md
git commit -m "Add stage change endpoint with version check, rules, payments and reserve release"
```

---

### Task 3: History endpoint and panel

**Files:**
- Create: `backend/src/main/java/com/protectyou/workbench/claims/StatusChangeResponse.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimQueryService.java` (`history`)
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimController.java` (`GET /{claimId}/history`)
- Create: `backend/src/test/java/com/protectyou/workbench/claims/ClaimHistoryApiTest.java`
- Modify: `contract/openapi.json`, `frontend/src/api/schema.ts`
- Modify: `frontend/src/features/claim/api.ts` (`useHistory`, `StatusChange`)
- Create: `frontend/src/features/claim/HistoryPanel.tsx`
- Modify: `frontend/src/features/claim/ClaimPage.tsx` (add the panel)
- Modify: `frontend/src/features/claim/testFixtures.ts` (`demoHistory`)
- Modify: `frontend/src/features/claim/ClaimPage.test.tsx` (serve history; new test)
- Modify: `docs/design.md` (section 5 history row, decision 1)

**Interfaces:**
- **Produces:**
  - `GET /api/v1/claims/{claimId}/history` returns `[{id, from|null, to, reason|null, changedBy: {id,name}|null, changedAt}]`, newest first.
  - Query key `['claim', id, 'history']`.

- [ ] **Step 1: Write the failing backend tests**

Create `backend/src/test/java/com/protectyou/workbench/claims/ClaimHistoryApiTest.java`:

```java
package com.protectyou.workbench.claims;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.protectyou.workbench.IntegrationTest;
import com.protectyou.workbench.TestData;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class ClaimHistoryApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	@Test
	void listsStageChangesNewestFirstWithWhoMadeThem() throws Exception {
		long adjusterId = data.adjuster("Ananya Test");
		long claimId = data.insert(data.claimFor(adjusterId));
		move(claimId, adjusterId, "AWAITING_INFO", 0);
		move(claimId, adjusterId, "UNDER_REVIEW", 1);

		mockMvc.perform(get("/api/v1/claims/{id}/history", claimId).header("X-Adjuster-Id", adjusterId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].to").value(contains("UNDER_REVIEW", "AWAITING_INFO")))
				.andExpect(jsonPath("$[1].from").value("UNDER_REVIEW"))
				.andExpect(jsonPath("$[0].changedBy.name").value("Ananya Test"))
				.andExpect(jsonPath("$[0].reason").value(nullValue()));
	}

	@Test
	void reportsAnUnknownClaimAsNotFound() throws Exception {
		long adjusterId = data.adjuster("Ananya Test");

		mockMvc.perform(get("/api/v1/claims/{id}/history", 999999).header("X-Adjuster-Id", adjusterId))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	private void move(long claimId, long adjusterId, String to, long version) throws Exception {
		mockMvc.perform(post("/api/v1/claims/{id}/transitions", claimId)
						.header("X-Adjuster-Id", adjusterId)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{"to": "%s", "reason": null, "payment": null, "version": %d}""".formatted(to, version)))
				.andExpect(status().isOk());
	}
}
```

Run: `cd backend && ./mvnw -q test -Dtest=ClaimHistoryApiTest`

Expected: FAIL with `Status expected:<200> but was:<404>`. There's no history endpoint, so Spring's 404 applies.

- [ ] **Step 2: Implement the endpoint**

Create `backend/src/main/java/com/protectyou/workbench/claims/StatusChangeResponse.java`:

```java
package com.protectyou.workbench.claims;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

import com.protectyou.workbench.shared.adjuster.AdjusterResponse;

/** One entry in a claim's history. from is null for registration; changedBy is null for system entries. */
public record StatusChangeResponse(
		long id,
		@Schema(nullable = true) ClaimStatus from,
		ClaimStatus to,
		@Schema(nullable = true) String reason,
		@Schema(nullable = true) AdjusterResponse changedBy,
		Instant changedAt) {
}
```

In `ClaimQueryService.java`:
- Add a `StatusHistoryRepository history` field and constructor parameter.
- Add the imports `com.protectyou.workbench.shared.adjuster.Adjuster` and `java.util.Objects`.
- Add:

```java
	public List<StatusChangeResponse> history(long claimId) {
		find(claimId);
		List<StatusHistory> changes = history.findByClaimIdOrderByChangedAtDescIdDesc(claimId);
		Map<Long, AdjusterResponse> adjustersById = adjusters
				.findAllById(changes.stream().map(StatusHistory::getChangedBy).filter(Objects::nonNull).distinct().toList())
				.stream()
				.collect(Collectors.toMap(Adjuster::getId, adjuster -> new AdjusterResponse(adjuster.getId(), adjuster.getName())));
		return changes.stream()
				.map(change -> new StatusChangeResponse(change.getId(), change.getFromStatus(), change.getToStatus(),
						change.getReason(),
						change.getChangedBy() == null ? null : adjustersById.get(change.getChangedBy()),
						change.getChangedAt()))
				.toList();
	}
```

The constructor becomes:

```java
	ClaimQueryService(ClaimRepository claims, RepairEstimateRepository repairEstimates, StatusHistoryRepository history,
			ClaimEvaluator evaluator, AdjusterRepository adjusters, RepairerRepository repairers) {
		this.claims = claims;
		this.repairEstimates = repairEstimates;
		this.history = history;
		this.evaluator = evaluator;
		this.adjusters = adjusters;
		this.repairers = repairers;
	}
```

In `ClaimController.java`, add:

```java
	@GetMapping("/{claimId}/history")
	List<StatusChangeResponse> listHistory(@PathVariable long claimId, CurrentAdjuster adjuster) {
		return queries.history(claimId);
	}
```

Run: `cd backend && ./mvnw -q test -Dtest=ClaimHistoryApiTest`. Expected: `Tests run: 2, Failures: 0, Errors: 0`.

- [ ] **Step 3: Contract and types**

```bash
cd backend && ./mvnw -q test -Dtest=OpenApiContractTest -Dcontract.update=true
cd ../frontend && npm run gen:api
```

- [ ] **Step 4: Write the failing frontend test**

In `frontend/src/features/claim/testFixtures.ts`, change the first line to `import type { ClaimDetail, Estimate, StatusChange } from './api'` and add:

```ts
export const demoHistory: StatusChange[] = [
  {
    id: 2,
    from: 'OPEN',
    to: 'UNDER_REVIEW',
    reason: null,
    changedBy: { id: 1, name: 'Ananya Rao' },
    changedAt: '2026-12-03T14:00:00Z',
  },
  { id: 1, from: null, to: 'OPEN', reason: 'Claim registered', changedBy: null, changedAt: '2026-12-02T14:00:00Z' },
]
```

In `ClaimPage.test.tsx`:
- Import `demoHistory`.
- Make `serveClaim` also serve `http.get('/api/v1/claims/12/history', () => HttpResponse.json(demoHistory))`.
- In `keeps the claim usable when estimates fail to load`, add the same history handler to its `server.use(...)`.
- Add:

```tsx
  it('shows the stage history newest first', async () => {
    serveClaim()
    renderClaimPage()

    expect(await screen.findByText('Open → Under review')).toBeInTheDocument()
    expect(screen.getByText('Claim registered')).toBeInTheDocument()
    expect(screen.getByText(/^System ·/)).toBeInTheDocument()
  })
```

Run: `cd frontend && npm test`

Expected: FAIL. The type check of `testFixtures.ts` fails (`StatusChange` isn't exported), and the new test can't find "Open → Under review".

- [ ] **Step 5: Implement the panel**

In `frontend/src/features/claim/api.ts`, add:

```ts
export type StatusChange = components['schemas']['StatusChangeResponse']

export function useHistory(claimId: number) {
  return useQuery({
    queryKey: ['claim', claimId, 'history'],
    queryFn: ({ signal }) => getJson<StatusChange[]>(`/api/v1/claims/${claimId}/history`, signal),
  })
}
```

Create `frontend/src/features/claim/HistoryPanel.tsx`:

```tsx
import { Alert, Button, Loader, Text, Timeline } from '@mantine/core'
import { formatDateTime } from '../../shared/format'
import { claimStatusLabel } from '../../shared/labels'
import { Panel } from '../../shared/Panel'
import { useHistory } from './api'

export function HistoryPanel({ claimId }: { claimId: number }) {
  const history = useHistory(claimId)

  return (
    <Panel title="History">
      {history.isPending && <Loader size="sm" aria-label="Loading history" />}
      {history.isError && (
        <Alert color="red" variant="light" title="Couldn't load history">
          <Button size="xs" variant="light" onClick={() => void history.refetch()}>
            Retry
          </Button>
        </Alert>
      )}
      {history.isSuccess && (
        <Timeline bulletSize={12} lineWidth={2}>
          {history.data.map((change) => (
            <Timeline.Item
              key={change.id}
              title={
                change.from
                  ? `${claimStatusLabel[change.from]} → ${claimStatusLabel[change.to]}`
                  : claimStatusLabel[change.to]
              }
            >
              <Text size="xs" c="dimmed">
                {change.changedBy?.name ?? 'System'} · {formatDateTime(change.changedAt)}
              </Text>
              {change.reason && <Text size="sm">{change.reason}</Text>}
            </Timeline.Item>
          ))}
        </Timeline>
      )}
    </Panel>
  )
}
```

In `ClaimPage.tsx`, import `HistoryPanel` and add `<HistoryPanel claimId={data.id} />` after `<EstimatesPanel claimId={data.id} />`.

Run: `cd frontend && npm test`. Expected: `Tests  26 passed (26)`.

- [ ] **Step 6: Update the design (decision 1)**

In `docs/design.md` section 5, replace the row that starts `` | `GET /claims/{id}/history` `` with:

```markdown
| `GET /claims/{id}/history` | | Status changes, newest first. Assessments have their own panel (slice 5) |
```

and in the `GET /claims/{id}` row, replace `money (reserve, paid, outstanding, potential, latest estimate)` with `money (reserve, paid, outstanding, potential, latest estimate, payable)`.

- [ ] **Step 7: Full checks, journal, review, commit**

Run: `cd backend && ./mvnw verify` (expected 78 tests) and `cd frontend && npm run build && ./node_modules/.bin/oxlint` (both exit 0).

Add the task's journal entry, then:

```bash
git add backend contract frontend docs/design.md JOURNAL.md
git commit -m "Add claim history endpoint and panel"
```

---

### Task 4: Stage dialog with conflict handling

**Files:**
- Modify: `frontend/src/api/client.ts` (`sendJson`; `ProblemDetail` allows extra fields)
- Modify: `frontend/src/api/client.test.ts`
- Modify: `frontend/src/features/claim/api.ts` (`claimQuery`, `useMoveClaim`, `TransitionRequest`)
- Create: `frontend/src/features/claim/StageDialog.tsx`
- Modify: `frontend/src/features/claim/ClaimHeader.tsx` (buttons open the dialog)
- Create: `frontend/src/features/claim/StageChange.test.tsx`

**Interfaces:**
- **Consumes:** `POST /transitions` (Task 2) and `money.payable` (Task 1).
- **Produces:**
  - `sendJson<T>(method, path, body)`.
  - `claimQuery(claimId)`, `queryOptions` that slices 5 and 7 reuse.
  - `useMoveClaim(claimId)`. On success it writes the returned claim into `['claim', id]` and invalidates `['claim', id, 'history']`.

- [ ] **Step 1: Write the failing tests**

Add to `frontend/src/api/client.test.ts` (and add `sendJson` to the import from `./client`):

```ts
describe('sendJson', () => {
  it('posts JSON with the adjuster header and returns the response', async () => {
    setStoredAdjusterId(3)
    let received: { body: unknown; adjuster: string | null; type: string | null } | null = null
    server.use(
      http.post('/api/v1/probe', async ({ request }) => {
        received = {
          body: await request.json(),
          adjuster: request.headers.get('X-Adjuster-Id'),
          type: request.headers.get('Content-Type'),
        }
        return HttpResponse.json({ ok: true })
      }),
    )

    const result = await sendJson<{ ok: boolean }>('POST', '/api/v1/probe', { to: 'DECLINED' })

    expect(result).toEqual({ ok: true })
    expect(received).toEqual({ body: { to: 'DECLINED' }, adjuster: '3', type: 'application/json' })
  })
})
```

Create `frontend/src/features/claim/StageChange.test.tsx`:

```tsx
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import type { ClaimDetail } from './api'
import { ClaimPage } from './ClaimPage'
import { demoClaim } from './testFixtures'

const inr = (amount: string) => ({ amount, currency: 'INR' })

function serve(claim: ClaimDetail = demoClaim) {
  server.use(
    http.get('/api/v1/claims/12', () => HttpResponse.json(claim)),
    http.get('/api/v1/claims/12/estimates', () => HttpResponse.json([])),
    http.get('/api/v1/claims/12/history', () => HttpResponse.json([])),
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

async function openDialog(action: string) {
  const user = userEvent.setup()
  await user.click(await screen.findByRole('button', { name: action }))
  return { user, dialog: await screen.findByRole('dialog') }
}

describe('Changing a claim stage', () => {
  it('declines with a reason and shows the new stage', async () => {
    serve()
    let sent: unknown = null
    server.use(
      http.post('/api/v1/claims/12/transitions', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({
          ...demoClaim,
          status: 'DECLINED',
          version: 1,
          nextStages: [{ to: 'CLOSED', allowed: true, blockedReason: null }],
        })
      }),
    )
    renderClaimPage()

    const { user, dialog } = await openDialog('Decline')
    expect(within(dialog).getByRole('button', { name: 'Decline' })).toBeDisabled()
    await user.type(within(dialog).getByLabelText(/Reason/), 'Own damage is not covered')
    await user.click(within(dialog).getByRole('button', { name: 'Decline' }))

    expect(await screen.findByText('Declined')).toBeInTheDocument()
    expect(sent).toEqual({ to: 'DECLINED', reason: 'Own damage is not covered', payment: null, version: 0 })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  it('keeps what was typed when someone else changed the claim', async () => {
    serve()
    let claimRequests = 0
    server.use(
      http.get('/api/v1/claims/12', () => {
        claimRequests += 1
        return HttpResponse.json(claimRequests === 1 ? demoClaim : { ...demoClaim, version: 1 })
      }),
      http.post('/api/v1/claims/12/transitions', () =>
        HttpResponse.json(
          {
            title: 'Conflict',
            status: 409,
            detail: 'This claim was changed since you opened it',
            code: 'STALE_VERSION',
            currentVersion: 1,
            changedBy: 'Vikram Mehta',
            changedAt: '2026-12-16T08:32:00Z',
          },
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    )
    renderClaimPage()

    const { user, dialog } = await openDialog('Decline')
    await user.type(within(dialog).getByLabelText(/Reason/), 'Own damage is not covered')
    await user.click(within(dialog).getByRole('button', { name: 'Decline' }))

    expect(await within(dialog).findByText(/Changed by Vikram Mehta/)).toBeInTheDocument()
    expect(within(dialog).getByLabelText(/Reason/)).toHaveValue('Own damage is not covered')

    await user.click(within(dialog).getByRole('button', { name: 'Reload claim' }))

    await waitFor(() => expect(claimRequests).toBe(2))
    await waitFor(() => expect(within(dialog).queryByText(/Changed by/)).not.toBeInTheDocument())
    expect(within(dialog).getByLabelText(/Reason/)).toHaveValue('Own damage is not covered')
  })

  it('pre-fills the payment when settling', async () => {
    const approved: ClaimDetail = {
      ...demoClaim,
      status: 'APPROVED',
      warnings: [],
      money: { ...demoClaim.money, payable: inr('65000.00') },
      nextStages: [{ to: 'SETTLED', allowed: true, blockedReason: null }],
    }
    serve(approved)
    let sent: unknown = null
    server.use(
      http.post('/api/v1/claims/12/transitions', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({ ...approved, status: 'SETTLED', version: 1, nextStages: [] })
      }),
    )
    renderClaimPage()

    const { user, dialog } = await openDialog('Settle')
    expect(within(dialog).getByLabelText(/Payment amount/)).toHaveValue('65000.00')
    expect(within(dialog).getByLabelText(/Payee/)).toHaveValue('Sharma Auto Works')
    await user.click(within(dialog).getByRole('button', { name: 'Settle' }))

    await waitFor(() =>
      expect(sent).toEqual({
        to: 'SETTLED',
        reason: null,
        payment: { amount: '65000.00', payee: 'Sharma Auto Works' },
        version: 0,
      }),
    )
  })

  it("shows why the server refused the change", async () => {
    serve()
    server.use(
      http.post('/api/v1/claims/12/transitions', () =>
        HttpResponse.json(
          { title: 'Unprocessable', status: 422, code: 'TRANSITION_NOT_ALLOWED', detail: "A claim that is settled can't move to awaiting info" },
          { status: 422, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    )
    renderClaimPage()

    const { user, dialog } = await openDialog('Request info')
    await user.click(within(dialog).getByRole('button', { name: 'Request info' }))

    expect(await within(dialog).findByText("A claim that is settled can't move to awaiting info")).toBeInTheDocument()
  })
})
```

Run: `cd frontend && npm test`

Expected: FAIL. `sendJson` isn't exported, and the dialog tests can't find a `dialog` role.

- [ ] **Step 2: `sendJson`**

In `frontend/src/api/client.ts`, add an index signature to `ProblemDetail` so extra fields such as `changedBy` can be read:

```ts
export interface ProblemDetail {
  type?: string
  title?: string
  status?: number
  detail?: string
  code?: string
  /** Extra fields some errors carry, for example changedBy and changedAt on STALE_VERSION. */
  [field: string]: unknown
}
```

and add after `getJson`:

```ts
/** Send a JSON body and read the JSON response. Throws ApiError for any non-2xx response. */
export async function sendJson<T>(method: 'POST' | 'PUT', path: string, body: unknown): Promise<T> {
  const response = await fetch(new URL(path, window.location.origin), {
    method,
    headers: { ...requestHeaders(), 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
  if (!response.ok) throw new ApiError(response.status, await readProblem(response))
  return (await response.json()) as T
}
```

- [ ] **Step 3: Query options and the mutation**

Replace `frontend/src/features/claim/api.ts`:

```ts
import { queryOptions, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { getJson, sendJson } from '../../api/client'
import type { components } from '../../api/schema'

export type ClaimDetail = components['schemas']['ClaimDetailResponse']
export type Estimate = components['schemas']['EstimateResponse']
export type Warning = components['schemas']['WarningResponse']
export type StatusChange = components['schemas']['StatusChangeResponse']
export type TransitionRequest = components['schemas']['TransitionRequest']

/** The claim query, shared by the page and by anything that needs to reload the claim. */
export const claimQuery = (claimId: number) =>
  queryOptions({
    queryKey: ['claim', claimId],
    queryFn: ({ signal }) => getJson<ClaimDetail>(`/api/v1/claims/${claimId}`, signal),
  })

/** The claim page's main data. Refetched when the tab regains focus (TanStack Query default, design.md section 3). */
export function useClaim(claimId: number, enabled: boolean) {
  return useQuery({ ...claimQuery(claimId), enabled })
}

/** Loaded separately so a failure here doesn't take the rest of the claim page down. */
export function useEstimates(claimId: number) {
  return useQuery({
    queryKey: ['claim', claimId, 'estimates'],
    queryFn: ({ signal }) => getJson<Estimate[]>(`/api/v1/claims/${claimId}/estimates`, signal),
  })
}

export function useHistory(claimId: number) {
  return useQuery({
    queryKey: ['claim', claimId, 'history'],
    queryFn: ({ signal }) => getJson<StatusChange[]>(`/api/v1/claims/${claimId}/history`, signal),
  })
}

/** Moves a claim to another stage. The response is the updated claim, so the page updates without a refetch. */
export function useMoveClaim(claimId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: TransitionRequest) =>
      sendJson<ClaimDetail>('POST', `/api/v1/claims/${claimId}/transitions`, request),
    onSuccess: (claim) => {
      queryClient.setQueryData(claimQuery(claimId).queryKey, claim)
      void queryClient.invalidateQueries({ queryKey: ['claim', claimId, 'history'] })
    },
  })
}
```

- [ ] **Step 4: The dialog**

Create `frontend/src/features/claim/StageDialog.tsx`:

```tsx
import { Alert, Button, Group, Modal, Stack, Text, TextInput, Textarea } from '@mantine/core'
import { useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '../../api/client'
import { formatDateTime, formatMoney } from '../../shared/format'
import { stageActionLabel, type ClaimStatus } from '../../shared/labels'
import { claimQuery, useMoveClaim, type ClaimDetail } from './api'

interface StageDialogProps {
  claim: ClaimDetail
  target: ClaimStatus
  onClose: () => void
}

/**
 * Confirms a stage change. The claim version is captured when the dialog opens, which is the version the adjuster
 * decided on, so a change someone else makes meanwhile is caught (ADR 0015). On a conflict the typed input stays.
 */
export function StageDialog({ claim, target, onClose }: StageDialogProps) {
  const queryClient = useQueryClient()
  const move = useMoveClaim(claim.id)
  const [version, setVersion] = useState(claim.version)
  const [reason, setReason] = useState('')
  const [amount, setAmount] = useState((claim.money.payable ?? claim.money.outstanding).amount)
  const [payee, setPayee] = useState(claim.repairer?.name ?? claim.claimant.name)

  const action = stageActionLabel(claim.status, target)
  const settling = target === 'SETTLED'
  const reasonRequired = target === 'DECLINED' || (claim.status === 'CLOSED' && target === 'UNDER_REVIEW')
  const conflict = move.error instanceof ApiError && move.error.code === 'STALE_VERSION' ? move.error : null
  const otherError = move.error && !conflict ? move.error : null
  const canConfirm =
    !move.isPending &&
    !conflict &&
    (!reasonRequired || reason.trim() !== '') &&
    (!settling || (amount.trim() !== '' && payee.trim() !== ''))

  async function reload() {
    const fresh = await queryClient.fetchQuery({ ...claimQuery(claim.id), staleTime: 0 })
    setVersion(fresh.version)
    move.reset()
  }

  function confirm() {
    move.mutate(
      {
        to: target,
        reason: reason.trim() === '' ? null : reason.trim(),
        payment: settling ? { amount: amount.trim(), payee: payee.trim() } : null,
        version,
      },
      { onSuccess: onClose },
    )
  }

  return (
    <Modal opened onClose={onClose} title={`${action} ${claim.number}`}>
      <Stack>
        {settling && (
          <Group grow align="flex-start">
            <TextInput
              label="Payment amount"
              description={`Outstanding ${formatMoney(claim.money.outstanding)}`}
              value={amount}
              onChange={(event) => setAmount(event.currentTarget.value)}
              required
            />
            <TextInput label="Payee" value={payee} onChange={(event) => setPayee(event.currentTarget.value)} required />
          </Group>
        )}
        <Textarea
          label={reasonRequired ? 'Reason' : 'Note (optional)'}
          required={reasonRequired}
          value={reason}
          onChange={(event) => setReason(event.currentTarget.value)}
          autosize
          minRows={2}
        />
        {conflict && (
          <Alert color="orange" title="This claim was changed since you opened it">
            <Text size="sm">
              Changed by {String(conflict.problem?.changedBy ?? 'someone else')}
              {conflict.problem?.changedAt ? ` at ${formatDateTime(String(conflict.problem.changedAt))}` : ''}. Reload
              to see the latest version. What you typed is kept.
            </Text>
            <Button size="xs" mt="xs" onClick={() => void reload()}>
              Reload claim
            </Button>
          </Alert>
        )}
        {otherError && (
          <Alert color="red" variant="light">
            {otherError.message}
          </Alert>
        )}
        <Group justify="flex-end">
          <Button variant="default" onClick={onClose}>
            Cancel
          </Button>
          <Button
            onClick={confirm}
            disabled={!canConfirm}
            loading={move.isPending}
            color={target === 'DECLINED' ? 'red' : undefined}
          >
            {action}
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}
```

- [ ] **Step 5: Buttons open the dialog**

In `ClaimHeader.tsx`:
- Add `import { useState } from 'react'`, `import type { ClaimStatus } from '../../shared/labels'` and `import { StageDialog } from './StageDialog'`.
- At the top of the component, add `const [target, setTarget] = useState<ClaimStatus | null>(null)`.
- Give each stage `Button` the handler `onClick={() => setTarget(stage.to)}`.
- Just before the closing `</Card>`, add:

```tsx
      {target && <StageDialog claim={claim} target={target} onClose={() => setTarget(null)} />}
```

Update the component's doc comment to:

```tsx
/** Claim identity and the stages it can move to. Blocked moves are disabled, with their reason as visible text. */
```

- [ ] **Step 6: Run the tests, build and lint**

Run: `cd frontend && npm test && npm run build && ./node_modules/.bin/oxlint`

Expected: `Tests  31 passed (31)`, `✓ built in …`, and lint exit code 0.

- [ ] **Step 7: Check it in the browser, including a real conflict**

```bash
docker compose down -v && docker compose up -d --wait     # fresh sample data
(cd backend && ./mvnw spring-boot:run)    # terminal 1
(cd frontend && npm run dev)              # terminal 2
```

1. **Window A**, a normal window: working as **Ananya Rao**, open http://localhost:5173/claims/2 (MC-2026-0002, Under review).
2. **Window B**, a **private** window (it has its own `localStorage`): open the same URL and choose **Vikram Mehta**.
3. In B, click **Decline** and type a reason, but **don't confirm**.
4. In A, click **Request info** and confirm. The claim is now Awaiting info, and the history shows it.
5. In B, click **Decline** in the dialog. Expected: "This claim was changed since you opened it. Changed by Ananya Rao at …". The reason you typed is still there.
6. In B, click **Reload claim**, then **Decline** again. Expected: "A claim that is awaiting info can't move to declined". The server refuses a move that's no longer possible.
7. On **MC-2026-0004** (Approved): **Settle**. The amount is pre-filled with ₹60,000 (approved ₹60,000, no excess) and the payee with Western Express Garage. Confirm. Status becomes Settled and Outstanding becomes ₹0.

Stop both processes.

- [ ] **Step 8: Journal, review, commit**

Add the task's journal entry, then:

```bash
git add frontend JOURNAL.md
git commit -m "Add stage dialog with conflict handling and settlement payment"
```
