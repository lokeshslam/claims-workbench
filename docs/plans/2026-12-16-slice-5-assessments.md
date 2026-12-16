# Slice 5: Assessments — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The adjuster records an assessment, which is their decision on the claim:
- liability (Accept, Partial with a %, or Decline)
- approved repair cost
- new reserve, with a reason when it changes
- an acknowledgement of each warning
- notes

The assessment and the new reserve are saved together. Approve then becomes possible. The demo flow (review → assessment → approve → settle) runs end to end.

**Architecture:**
- **Rules:** a pure `AssessmentRules` class (assessments module) checks a draft against design.md section 2.5, and is unit-tested rule by rule.
- **Recording:** `ClaimCommandService.recordAssessment` (claims module) checks, in one transaction:
  1. the version
  2. the claim's stage
  3. which warnings need acknowledging (from the shared `ClaimEvaluator`)
  4. the rules

  It then saves the assessment through `AssessmentService` and the reserve on the claim, and flushes so Hibernate's version check runs.
- **Listing:** `GET /claims/{id}/assessments` lists them, newest first.
- **Frontend:**
  - An assessment panel shows the current assessment.
  - A dialog records a new one.
  - The conflict message from slice 4 becomes a shared component, used by both dialogs.

**Tech stack:** as before. **No new dependencies.** Checked before writing this plan:
- Mantine `SegmentedControl`, `NumberInput` and `Checkbox` exist in the installed version.
- A `String[]` field maps to the `text[]` column, passes Hibernate's schema validation, and reads back correctly. This was tested on a scratch copy of the backend.

## Global constraints

- **Rules (design.md section 2.5):**
  - Partial liability needs a percentage from 1 to 99. Accept is stored as 100 and Decline as 0.
  - The new reserve can't be below the amount already paid.
  - A changed reserve needs a reason.
  - Every warning of severity WARNING showing on the claim must be acknowledged; INFO warnings need not be.
- **When assessments can be recorded:** only while the claim is Under review or Awaiting info.
- **Saving:** the assessment and the reserve are saved in one transaction, and every assessment increases the claim's version.
- **Response:** `POST /claims/{id}/assessments` returns **201** with the updated claim.
- **Way of working:** each task adds its journal entry before asking to commit.

## Decisions made in this plan (confirm or change before Task 1)

1. **Assessments get their own endpoint and panel** (`GET /claims/{id}/assessments`). The claim response doesn't embed the current assessment, although design.md section 5 says it does. The panel loads it separately, like estimates and history, so it can fail on its own. Task 2 updates design.md.
2. **One new error code, `WRONG_STAGE` (422),** for recording an assessment when the claim isn't Under review or Awaiting info. None of the design's codes fits. Task 2 adds it to design.md.
3. **A Decline assessment must have an approved amount of 0.** design.md doesn't say this, but it prevents a contradictory record, and the form hides the field for Decline.
4. **The liability percentage is sent only for Partial.** For Accept and Decline the server stores 100 and 0, and refuses a percentage if one is sent.
5. **The new reserve starts as the current reserve,** with no calculated suggestion. Setting the reserve is the adjuster's decision; the settlement amount is already suggested in the Settle dialog.
6. **Every assessment increases the claim version,** even if the reserve is unchanged. A stage change based on what the adjuster saw before the assessment is then caught as a conflict.
7. **"Saved together" is tested in two ways:** a refused request writes nothing, and a successful one changes the assessment and the reserve in the same response. A database failure between the two writes isn't simulated; the single transaction covers it.

---

### Task 1: Assessment rules

**Files:**
- Modify: `backend/src/main/java/com/protectyou/workbench/shared/error/RuleViolationException.java` (optional properties)
- Modify: `backend/src/main/java/com/protectyou/workbench/shared/error/ValidationFailedException.java` (`field()`)
- Create: `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentDraft.java`
- Create: `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentRules.java`
- Create: `backend/src/test/java/com/protectyou/workbench/assessments/AssessmentRulesTest.java`

**Interfaces:**
- **Produces:**
  - `record AssessmentDraft(Liability liability, Integer liabilityPercent, Money approvedAmount, Money reserve, String reserveReason, Set<String> acknowledgedWarnings, String notes)`.
  - `static int AssessmentRules.check(AssessmentDraft, Money currentReserve, Money paid, Set<String> warningsToAcknowledge)`, which returns the liability percent to store or throws.
  - `RuleViolationException(code, message, Map<String,Object> properties)`.
  - `ValidationFailedException.field()`.

- [ ] **Step 1: Write the failing tests**

Create `backend/src/test/java/com/protectyou/workbench/assessments/AssessmentRulesTest.java`:

```java
package com.protectyou.workbench.assessments;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.error.RuleViolationException;
import com.protectyou.workbench.shared.error.ValidationFailedException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AssessmentRulesTest {

	@Test
	void storesFullLiabilityAsOneHundredPercent() {
		assertThat(check(draft())).isEqualTo(100);
	}

	@Test
	void storesADeclineAsZeroPercent() {
		assertThat(check(draft().liability(Liability.DECLINE).approved("0"))).isEqualTo(0);
	}

	@Test
	void keepsThePercentageForPartialLiability() {
		assertThat(check(draft().liability(Liability.PARTIAL).percent(50))).isEqualTo(50);
	}

	@Test
	void requiresAPercentageFrom1To99ForPartialLiability() {
		assertInvalidField(draft().liability(Liability.PARTIAL), "liabilityPercent");
		assertInvalidField(draft().liability(Liability.PARTIAL).percent(0), "liabilityPercent");
		assertInvalidField(draft().liability(Liability.PARTIAL).percent(100), "liabilityPercent");
	}

	@Test
	void refusesAPercentageForFullOrNoLiability() {
		assertInvalidField(draft().percent(50), "liabilityPercent");
		assertInvalidField(draft().liability(Liability.DECLINE).approved("0").percent(10), "liabilityPercent");
	}

	@Test
	void refusesAnApprovedAmountWhenDeclining() {
		assertInvalidField(draft().liability(Liability.DECLINE).approved("1000"), "approvedAmount");
	}

	@Test
	void refusesAReserveBelowWhatIsAlreadyPaid() {
		DraftBuilder draft = draft().reserve("40000").reason("Lower after review").paid("42500");

		assertInvalidField(draft, "reserveAmount");
	}

	@Test
	void requiresAReasonToChangeTheReserve() {
		assertThatThrownBy(() -> check(draft().reserve("85000")))
				.isInstanceOfSatisfying(RuleViolationException.class,
						violation -> assertThat(violation.code()).isEqualTo("REASON_REQUIRED"));
	}

	@Test
	void needsNoReasonWhenTheReserveIsUnchanged() {
		assertThat(check(draft().reserve("70000"))).isEqualTo(100);
	}

	@Test
	void requiresEveryWarningToBeAcknowledged() {
		DraftBuilder draft = draft()
				.mustAcknowledge("ESTIMATE_EXCEEDS_RESERVE", "LOSS_NOT_COVERED")
				.acknowledge("LOSS_NOT_COVERED");

		assertThatThrownBy(() -> check(draft))
				.isInstanceOfSatisfying(RuleViolationException.class, violation -> {
					assertThat(violation.code()).isEqualTo("WARNINGS_NOT_ACKNOWLEDGED");
					assertThat(violation.properties()).containsEntry("missing", List.of("ESTIMATE_EXCEEDS_RESERVE"));
				});
	}

	private static int check(DraftBuilder draft) {
		return AssessmentRules.check(draft.build(), inr(draft.currentReserve), inr(draft.paid), draft.mustAcknowledge);
	}

	private static void assertInvalidField(DraftBuilder draft, String field) {
		assertThatThrownBy(() -> check(draft))
				.isInstanceOfSatisfying(ValidationFailedException.class,
						invalid -> assertThat(invalid.field()).isEqualTo(field));
	}

	private static DraftBuilder draft() {
		return new DraftBuilder();
	}

	private static Money inr(String amount) {
		return Money.of(amount, "INR");
	}

	/** Defaults: accept in full, approve ₹85,000, keep the ₹70,000 reserve, nothing paid, no warnings to acknowledge. */
	private static final class DraftBuilder {

		private Liability liability = Liability.ACCEPT;
		private Integer percent;
		private String approved = "85000";
		private String reserve = "70000";
		private String reason;
		private Set<String> acknowledged = Set.of();
		private Set<String> mustAcknowledge = Set.of();
		private final String currentReserve = "70000";
		private String paid = "0";

		DraftBuilder liability(Liability value) {
			liability = value;
			return this;
		}

		DraftBuilder percent(int value) {
			percent = value;
			return this;
		}

		DraftBuilder approved(String value) {
			approved = value;
			return this;
		}

		DraftBuilder reserve(String value) {
			reserve = value;
			return this;
		}

		DraftBuilder reason(String value) {
			reason = value;
			return this;
		}

		DraftBuilder paid(String value) {
			paid = value;
			return this;
		}

		DraftBuilder acknowledge(String... codes) {
			acknowledged = Set.of(codes);
			return this;
		}

		DraftBuilder mustAcknowledge(String... codes) {
			mustAcknowledge = Set.of(codes);
			return this;
		}

		AssessmentDraft build() {
			return new AssessmentDraft(liability, percent, inr(approved), inr(reserve), reason, acknowledged, null);
		}
	}
}
```

- [ ] **Step 2: Run them and confirm they fail**

Run: `cd backend && ./mvnw -q test -Dtest=AssessmentRulesTest`

Expected: compilation fails with `cannot find symbol` for `AssessmentDraft`, `AssessmentRules` and `field()`.

- [ ] **Step 3: Let exceptions carry what the tests and the UI need**

Replace `RuleViolationException.java`:

```java
package com.protectyou.workbench.shared.error;

import java.util.Map;

import org.springframework.http.HttpStatus;

/**
 * A business rule refused the request (422). The code says which rule; the message explains it to the adjuster;
 * properties carry details the UI can use, for example which warnings are still unacknowledged.
 */
public final class RuleViolationException extends ApiException {

	private final String code;
	private final Map<String, Object> properties;

	public RuleViolationException(String code, String message) {
		this(code, message, Map.of());
	}

	public RuleViolationException(String code, String message, Map<String, Object> properties) {
		super(message);
		this.code = code;
		this.properties = Map.copyOf(properties);
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.UNPROCESSABLE_CONTENT;
	}

	@Override
	public String code() {
		return code;
	}

	@Override
	public Map<String, Object> properties() {
		return properties;
	}
}
```

In `ValidationFailedException.java`, add after the constructor:

```java
	/** The invalid field, for example "payment.amount". */
	public String field() {
		return field;
	}
```

- [ ] **Step 4: Write the draft and the rules**

Create `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentDraft.java`:

```java
package com.protectyou.workbench.assessments;

import java.util.Set;

import com.protectyou.workbench.shared.Money;

/**
 * An assessment as the adjuster submitted it, before the rules are applied.
 * liabilityPercent is only for PARTIAL; reserveReason and notes may be null.
 */
public record AssessmentDraft(
		Liability liability,
		Integer liabilityPercent,
		Money approvedAmount,
		Money reserve,
		String reserveReason,
		Set<String> acknowledgedWarnings,
		String notes) {
}
```

Create `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentRules.java`:

```java
package com.protectyou.workbench.assessments;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.error.RuleViolationException;
import com.protectyou.workbench.shared.error.ValidationFailedException;

/**
 * The rules for recording an assessment (design.md section 2.5). Pure: everything it needs is passed in.
 * Returns the liability percent to store (Accept 100, Decline 0, Partial as given) or throws the first problem.
 */
public final class AssessmentRules {

	private AssessmentRules() {
	}

	public static int check(AssessmentDraft draft, Money currentReserve, Money paid, Set<String> warningsToAcknowledge) {
		int percent = liabilityPercent(draft);

		if (draft.liability() == Liability.DECLINE
				&& draft.approvedAmount().isGreaterThan(Money.zero(draft.approvedAmount().currency()))) {
			throw new ValidationFailedException("approvedAmount", "Must be 0 when declining");
		}
		if (paid.isGreaterThan(draft.reserve())) {
			throw new ValidationFailedException("reserveAmount",
					"Can't be less than the " + paid.amount().toPlainString() + " " + paid.currency() + " already paid");
		}
		boolean reserveChanged = !draft.reserve().equals(currentReserve);
		if (reserveChanged && (draft.reserveReason() == null || draft.reserveReason().isBlank())) {
			throw new RuleViolationException("REASON_REQUIRED", "Give a reason for changing the reserve");
		}

		List<String> missing = warningsToAcknowledge.stream()
				.filter(code -> !draft.acknowledgedWarnings().contains(code))
				.sorted()
				.toList();
		if (!missing.isEmpty()) {
			throw new RuleViolationException("WARNINGS_NOT_ACKNOWLEDGED",
					"Acknowledge every warning before recording the assessment", Map.of("missing", missing));
		}
		return percent;
	}

	private static int liabilityPercent(AssessmentDraft draft) {
		Integer percent = draft.liabilityPercent();
		return switch (draft.liability()) {
			case ACCEPT, DECLINE -> {
				if (percent != null) {
					throw new ValidationFailedException("liabilityPercent", "Only for partial liability");
				}
				yield draft.liability() == Liability.ACCEPT ? 100 : 0;
			}
			case PARTIAL -> {
				if (percent == null || percent < 1 || percent > 99) {
					throw new ValidationFailedException("liabilityPercent",
							"Must be between 1 and 99 for partial liability");
				}
				yield percent;
			}
		};
	}
}
```

- [ ] **Step 5: Run the tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest='AssessmentRulesTest,ClaimTransitionApiTest'`

Expected: `Tests run: 23, Failures: 0, Errors: 0`. That's the 10 new tests plus the 13 transition tests, which confirm that changing `RuleViolationException` broke nothing.

- [ ] **Step 6: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add backend JOURNAL.md
git commit -m "Add assessment rules"
```

---

### Task 2: Record and list assessments

**Files:**
- Create: `backend/src/main/java/com/protectyou/workbench/shared/Amounts.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/TransitionRequest.java` (use `Amounts`)
- Modify: `backend/src/main/java/com/protectyou/workbench/assessments/Assessment.java` (full mapping)
- Modify: `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentRepository.java` (list query)
- Create: `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentView.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentService.java` (`record`, `list`)
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimStatus.java` (`allowsAssessment`)
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/Claim.java` (`changeReserve`)
- Create: `backend/src/main/java/com/protectyou/workbench/claims/AssessmentRequest.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/AssessmentResponse.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimCommandService.java` (`recordAssessment`, shared version check)
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimQueryService.java` (`assessments`)
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimController.java` (GET and POST `/{claimId}/assessments`)
- Create: `backend/src/test/java/com/protectyou/workbench/claims/AssessmentApiTest.java`
- Modify: `contract/openapi.json`, `frontend/src/api/schema.ts` (regenerated)
- Modify: `docs/design.md` (section 5, decisions 1 and 2)

**Interfaces:**
- **Consumes:** `AssessmentRules`, `AssessmentDraft` (Task 1), `ClaimEvaluator`, and `StaleVersionException`.
- **Produces:**
  - `POST /api/v1/claims/{claimId}/assessments` with body `{liability, liabilityPercent|null, approvedAmount, reserveAmount, reserveReason|null, acknowledgedWarnings[], notes|null, version}`. Returns **201** and the `ClaimDetailResponse`.
  - `GET /api/v1/claims/{claimId}/assessments`, newest first, returning `[{id, liability, liabilityPercent, approvedAmount, reserveAmount, reserveReason|null, acknowledgedWarnings[], notes|null, createdBy {id,name}, createdAt}]`.
  - `Amounts.PATTERN` and `Amounts.MESSAGE`.

- [ ] **Step 1: Write the failing API tests**

Create `backend/src/test/java/com/protectyou/workbench/claims/AssessmentApiTest.java`:

```java
package com.protectyou.workbench.claims;

import java.math.BigDecimal;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class AssessmentApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	@Autowired
	JdbcTemplate jdbc;

	long adjusterId;
	long repairerId;

	@BeforeEach
	void setUp() {
		adjusterId = data.adjuster("Ananya Test");
		repairerId = data.repairer("Sharma Test Works");
	}

	/** Like MC-2026-0012: reserve ₹70,000 and a ₹85,000 estimate, so ESTIMATE_EXCEEDS_RESERVE must be acknowledged. */
	private long claimWithEstimateAboveReserve() {
		long claimId = data.insert(data.claimFor(adjusterId).repairer(repairerId));
		data.estimate(claimId, repairerId, "85000.00", "2026-12-09T14:30:00+05:30");
		return claimId;
	}

	@Test
	void recordsTheAssessmentAndTheNewReserveTogether() throws Exception {
		long claimId = claimWithEstimateAboveReserve();

		record(claimId, """
				{"liability": "ACCEPT", "liabilityPercent": null, "approvedAmount": "85000.00",
				 "reserveAmount": "85000.00", "reserveReason": "Revised estimate after strip-down",
				 "acknowledgedWarnings": ["ESTIMATE_EXCEEDS_RESERVE"], "notes": "Damage matches the bus report",
				 "version": 0}""")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.version").value(1))
				.andExpect(jsonPath("$.money.reserve.amount").value("85000.00"))
				.andExpect(jsonPath("$.money.payable.amount").value("80000.00"))
				.andExpect(jsonPath("$.warnings[*].code").value(contains("EXCESS_APPLIES")))
				.andExpect(jsonPath("$.nextStages[1].to").value("APPROVED"))
				.andExpect(jsonPath("$.nextStages[1].allowed").value(true));

		assertThat(jdbc.queryForObject("select array_to_string(acknowledged_warnings, ',') from assessment where claim_id = ?",
				String.class, claimId)).isEqualTo("ESTIMATE_EXCEEDS_RESERVE");
	}

	@Test
	void listsAssessmentsNewestFirstWithWhoRecordedThem() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));
		record(claimId, accept("70000.00", null, 0)).andExpect(status().isCreated());
		record(claimId, """
				{"liability": "PARTIAL", "liabilityPercent": 50, "approvedAmount": "70000.00",
				 "reserveAmount": "30000.00", "reserveReason": "Shared fault", "acknowledgedWarnings": [],
				 "notes": null, "version": 1}""").andExpect(status().isCreated());

		mockMvc.perform(get("/api/v1/claims/{id}/assessments", claimId).header("X-Adjuster-Id", adjusterId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[*].liability").value(contains("PARTIAL", "ACCEPT")))
				.andExpect(jsonPath("$[0].liabilityPercent").value(50))
				.andExpect(jsonPath("$[0].reserveAmount.amount").value("30000.00"))
				.andExpect(jsonPath("$[0].createdBy.name").value("Ananya Test"))
				.andExpect(jsonPath("$[1].liabilityPercent").value(100));
	}

	@Test
	void refusesUntilEveryWarningIsAcknowledgedAndWritesNothing() throws Exception {
		long claimId = claimWithEstimateAboveReserve();

		record(claimId, accept("70000.00", null, 0))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("WARNINGS_NOT_ACKNOWLEDGED"))
				.andExpect(jsonPath("$.missing").value(contains("ESTIMATE_EXCEEDS_RESERVE")));

		assertThat(jdbc.queryForObject("select count(*) from assessment where claim_id = ?", Integer.class, claimId))
				.isZero();
		assertThat(jdbc.queryForObject("select reserve_amount from claim where id = ?", BigDecimal.class, claimId))
				.isEqualByComparingTo("70000");
	}

	@Test
	void requiresAReasonToChangeTheReserve() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));

		record(claimId, accept("85000.00", null, 0))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("REASON_REQUIRED"));
	}

	@Test
	void refusesAnAssessmentBasedOnAnOldVersion() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));

		record(claimId, accept("70000.00", null, 5))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("STALE_VERSION"));
	}

	@Test
	void onlyRecordsWhileTheClaimIsBeingWorkedOut() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).status("APPROVED"));

		record(claimId, accept("70000.00", null, 0))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("WRONG_STAGE"));
	}

	@Test
	void refusesAReserveBelowWhatIsAlreadyPaid() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).status("AWAITING_INFO").reserve("60000.00").paid("42500.00"));

		record(claimId, accept("40000.00", "Lower after review", 0))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors[0].field").value("reserveAmount"));
	}

	@Test
	void reportsInvalidFields() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId));

		record(claimId, """
				{"liability": "ACCEPT", "approvedAmount": "1000.00", "reserveAmount": "70000.00", "version": 0}""")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("acknowledgedWarnings"));
	}

	private ResultActions record(long claimId, String json) throws Exception {
		return mockMvc.perform(post("/api/v1/claims/{id}/assessments", claimId)
				.header("X-Adjuster-Id", adjusterId)
				.contentType(MediaType.APPLICATION_JSON)
				.content(json));
	}

	private static String accept(String reserve, String reason, long version) {
		return """
				{"liability": "ACCEPT", "liabilityPercent": null, "approvedAmount": "70000.00",
				 "reserveAmount": "%s", "reserveReason": %s, "acknowledgedWarnings": [], "notes": null,
				 "version": %d}""".formatted(reserve, reason == null ? "null" : "\"" + reason + "\"", version);
	}
}
```

- [ ] **Step 2: Run them and confirm they fail**

Run: `cd backend && ./mvnw -q test -Dtest=AssessmentApiTest`

Expected: FAIL. All 8 tests fail because the endpoint doesn't exist (404).

- [ ] **Step 3: One shared amount format**

Create `backend/src/main/java/com/protectyou/workbench/shared/Amounts.java`:

```java
package com.protectyou.workbench.shared;

/** The format for amounts sent to the API: up to 12 digits and 2 decimals, as a string ("1500" or "1500.50"). */
public final class Amounts {

	public static final String PATTERN = "\\d{1,12}(\\.\\d{1,2})?";

	public static final String MESSAGE = "must be an amount like 1500 or 1500.50";

	private Amounts() {
	}
}
```

In `TransitionRequest.java`, add `import com.protectyou.workbench.shared.Amounts;` and replace

```java
			@NotBlank @Pattern(regexp = "\\d{1,12}(\\.\\d{1,2})?", message = "must be an amount like 1500 or 1500.50")
```

with

```java
			@NotBlank @Pattern(regexp = Amounts.PATTERN, message = Amounts.MESSAGE)
```

- [ ] **Step 4: Assessments module: full mapping, record and list**

Replace `backend/src/main/java/com/protectyou/workbench/assessments/Assessment.java`:

```java
package com.protectyou.workbench.assessments;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.protectyou.workbench.shared.Money;

/** An adjuster's decision on a claim. Never edited: each new assessment becomes the current one (ADR 0006). */
@Entity
@Table(name = "assessment")
class Assessment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long claimId;

	@Enumerated(EnumType.STRING)
	private Liability liability;

	private int liabilityPercent;

	private BigDecimal approvedAmount;

	private BigDecimal reserveAmount;

	private String reserveReason;

	/** text[] in the schema. Hibernate maps Java arrays to SQL arrays on PostgreSQL. */
	private String[] acknowledgedWarnings;

	private String notes;

	private Long createdBy;

	private Instant createdAt;

	protected Assessment() {
	}

	Assessment(long claimId, AssessmentDraft draft, int liabilityPercent, long createdBy, Instant createdAt) {
		this.claimId = claimId;
		this.liability = draft.liability();
		this.liabilityPercent = liabilityPercent;
		this.approvedAmount = draft.approvedAmount().amount();
		this.reserveAmount = draft.reserve().amount();
		this.reserveReason = draft.reserveReason();
		this.acknowledgedWarnings = draft.acknowledgedWarnings().stream().sorted().toArray(String[]::new);
		this.notes = draft.notes();
		this.createdBy = createdBy;
		this.createdAt = createdAt;
	}

	AssessmentView toView(String currency) {
		return new AssessmentView(id, liability, liabilityPercent, new Money(approvedAmount, currency),
				new Money(reserveAmount, currency), reserveReason, List.of(acknowledgedWarnings), notes, createdBy,
				createdAt);
	}

	Liability getLiability() {
		return liability;
	}

	int getLiabilityPercent() {
		return liabilityPercent;
	}

	BigDecimal getApprovedAmount() {
		return approvedAmount;
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/assessments/AssessmentView.java`:

```java
package com.protectyou.workbench.assessments;

import java.time.Instant;
import java.util.List;

import com.protectyou.workbench.shared.Money;

/** What other modules may know about an assessment. reserveReason and notes may be null. */
public record AssessmentView(
		long id,
		Liability liability,
		int liabilityPercent,
		Money approvedAmount,
		Money reserveAmount,
		String reserveReason,
		List<String> acknowledgedWarnings,
		String notes,
		long createdBy,
		Instant createdAt) {
}
```

In `AssessmentRepository.java`, add `import java.util.List;` and:

```java
	List<Assessment> findByClaimIdOrderByCreatedAtDescIdDesc(Long claimId);
```

In `AssessmentService.java`, add `import java.util.List;`, then add:

```java
	/** Saves an assessment already checked by AssessmentRules. Runs inside the caller's transaction. */
	@Transactional
	public void record(long claimId, AssessmentDraft draft, int liabilityPercent, long adjusterId, Instant at) {
		assessments.save(new Assessment(claimId, draft, liabilityPercent, adjusterId, at));
	}

	/** A claim's assessments, newest (current) first. Amounts are in the claim's currency. */
	@Transactional(readOnly = true)
	public List<AssessmentView> list(long claimId, String currency) {
		return assessments.findByClaimIdOrderByCreatedAtDescIdDesc(claimId).stream()
				.map(assessment -> assessment.toView(currency))
				.toList();
	}
```

- [ ] **Step 5: Claims module: stage check, reserve change, request and response**

In `ClaimStatus.java`, add:

```java
	/** Assessments are recorded while the claim is being worked out (design.md section 2.5). */
	public boolean allowsAssessment() {
		return this == UNDER_REVIEW || this == AWAITING_INFO;
	}
```

In `Claim.java`, add after `addPayment`:

```java
	/** Sets the reserve from an assessment. The caller has checked it against AssessmentRules. */
	void changeReserve(Money reserve, long adjusterId, Instant at) {
		reserveAmount = reserve.amount();
		updatedBy = adjusterId;
		updatedAt = at;
	}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/AssessmentRequest.java`:

```java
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
```

Create `backend/src/main/java/com/protectyou/workbench/claims/AssessmentResponse.java`:

```java
package com.protectyou.workbench.claims;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

import com.protectyou.workbench.assessments.Liability;
import com.protectyou.workbench.shared.MoneyResponse;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;

public record AssessmentResponse(
		long id,
		Liability liability,
		int liabilityPercent,
		MoneyResponse approvedAmount,
		MoneyResponse reserveAmount,
		@Schema(nullable = true) String reserveReason,
		List<String> acknowledgedWarnings,
		@Schema(nullable = true) String notes,
		AdjusterResponse createdBy,
		Instant createdAt) {
}
```

- [ ] **Step 6: Record (command) and list (query)**

In `ClaimCommandService.java`, add these imports:

```java
import java.util.Set;
import java.util.stream.Collectors;

import com.protectyou.workbench.assessments.AssessmentDraft;
import com.protectyou.workbench.assessments.AssessmentRules;
import com.protectyou.workbench.policies.Severity;
import com.protectyou.workbench.policies.Warning;
```

Replace the first four lines of `transition` (from `Claim claim = …` through the closing brace of the version check) with:

```java
		Claim claim = findAtVersion(claimId, request.version());
```

and add these methods:

```java
	/**
	 * Records an assessment and the new reserve together. Checks: version (409), stage (422 WRONG_STAGE),
	 * then AssessmentRules (400/422) against the warnings the claim shows right now.
	 */
	public ClaimDetailResponse recordAssessment(long claimId, AssessmentRequest request, CurrentAdjuster adjuster) {
		Claim claim = findAtVersion(claimId, request.version());
		if (!claim.getStatus().allowsAssessment()) {
			throw new RuleViolationException("WRONG_STAGE",
					"Assessments can only be recorded while a claim is under review or awaiting info");
		}
		Set<String> toAcknowledge = evaluator.evaluate(claim).warnings().stream()
				.filter(warning -> warning.severity() == Severity.WARNING)
				.map(Warning::code)
				.collect(Collectors.toSet());
		AssessmentDraft draft = request.toDraft(claim.getCurrency());
		int liabilityPercent = AssessmentRules.check(draft, claim.reserve(), claim.paid(), toAcknowledge);

		Instant now = clock.instant();
		assessments.record(claimId, draft, liabilityPercent, adjuster.id(), now);
		claim.changeReserve(draft.reserve(), adjuster.id(), now);
		claims.flush();
		return queries.detail(claimId);
	}

	/** Loads the claim and refuses with 409 if the caller's version is out of date (ADR 0015). */
	private Claim findAtVersion(long claimId, long version) {
		Claim claim = claims.findById(claimId).orElseThrow(() -> new NotFoundException("claim", claimId));
		if (claim.getVersion() != version) {
			throw new StaleVersionException(claim.getVersion(), nameOf(claim.getUpdatedBy()), claim.getUpdatedAt());
		}
		return claim;
	}
```

In `ClaimQueryService.java`:
- Add the imports `com.protectyou.workbench.assessments.AssessmentService` and `com.protectyou.workbench.assessments.AssessmentView`.
- Add an `AssessmentService assessmentService` field, and a constructor parameter after `ClaimEvaluator evaluator`.
- Add:

```java
	public List<AssessmentResponse> assessments(long claimId) {
		Claim claim = find(claimId);
		List<AssessmentView> views = assessmentService.list(claimId, claim.getCurrency());
		Map<Long, AdjusterResponse> adjustersById = adjusters
				.findAllById(views.stream().map(AssessmentView::createdBy).distinct().toList())
				.stream()
				.collect(Collectors.toMap(Adjuster::getId,
						adjuster -> new AdjusterResponse(adjuster.getId(), adjuster.getName())));
		return views.stream()
				.map(view -> new AssessmentResponse(view.id(), view.liability(), view.liabilityPercent(),
						MoneyResponse.of(view.approvedAmount()), MoneyResponse.of(view.reserveAmount()),
						view.reserveReason(), view.acknowledgedWarnings(), view.notes(),
						adjustersById.get(view.createdBy()), view.createdAt()))
				.toList();
	}
```

The constructor becomes:

```java
	ClaimQueryService(ClaimRepository claims, RepairEstimateRepository repairEstimates, StatusHistoryRepository history,
			ClaimEvaluator evaluator, AssessmentService assessmentService, AdjusterRepository adjusters,
			RepairerRepository repairers) {
		this.claims = claims;
		this.repairEstimates = repairEstimates;
		this.history = history;
		this.evaluator = evaluator;
		this.assessmentService = assessmentService;
		this.adjusters = adjusters;
		this.repairers = repairers;
	}
```

In `ClaimController.java`, add the imports `org.springframework.http.HttpStatus` and `org.springframework.web.bind.annotation.ResponseStatus`, and:

```java
	@GetMapping("/{claimId}/assessments")
	List<AssessmentResponse> listAssessments(@PathVariable long claimId, CurrentAdjuster adjuster) {
		return queries.assessments(claimId);
	}

	@PostMapping("/{claimId}/assessments")
	@ResponseStatus(HttpStatus.CREATED)
	ClaimDetailResponse recordAssessment(@PathVariable long claimId, CurrentAdjuster adjuster,
			@Valid @RequestBody AssessmentRequest request) {
		return commands.recordAssessment(claimId, request, adjuster);
	}
```

- [ ] **Step 7: Run the tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest='AssessmentApiTest,ClaimTransitionApiTest'`

Expected: `Tests run: 21, Failures: 0, Errors: 0` (8 new, plus 13 transition tests still passing after the version-check refactor).

- [ ] **Step 8: Contract, design, full suite**

```bash
cd backend && ./mvnw -q test -Dtest=OpenApiContractTest -Dcontract.update=true
cd ../frontend && npm run gen:api && npm run build
cd ../backend && ./mvnw verify
```

Expected: backend `Tests run: 96, Failures: 0, Errors: 0`, and the frontend builds.

In `docs/design.md` section 5:
- In the `GET /claims/{id}` row, replace `allowed stages, current assessment, version` with `allowed stages, version`.
- Add this row after the `POST /claims/{id}/assessments` row:

```markdown
| `GET /claims/{id}/assessments` | | Assessments, newest (current) first |
```

- In the errors table, change the 422 row to begin `` `TRANSITION_NOT_ALLOWED`, `WRONG_STAGE`, `` followed by the existing codes.

- [ ] **Step 9: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add backend contract frontend/src/api/schema.ts docs/design.md JOURNAL.md
git commit -m "Add recording and listing of assessments with reserve update"
```

---

### Task 3: Assessment panel

**Files:**
- Modify: `frontend/src/shared/labels.ts` (`Liability`, `liabilityLabel`)
- Modify: `frontend/src/features/claim/api.ts` (`Assessment`, `useAssessments`)
- Create: `frontend/src/features/claim/AssessmentsPanel.tsx`
- Modify: `frontend/src/features/claim/ClaimPage.tsx` (add the panel)
- Modify: `frontend/src/features/claim/testFixtures.ts` (`demoAssessments`)
- Modify: `frontend/src/features/claim/ClaimPage.test.tsx` (serve assessments; new test)
- Modify: `frontend/src/features/claim/StageChange.test.tsx` (serve assessments)

**Interfaces:**
- **Produces:**
  - Query key `['claim', id, 'assessments']`.
  - `<AssessmentsPanel claim={claim} />`. Task 4 adds its "Record assessment" button.

- [ ] **Step 1: Write the failing test**

In `testFixtures.ts`, change the first line to `import type { Assessment, ClaimDetail, Estimate, StatusChange } from './api'` and add:

```ts
export const demoAssessments: Assessment[] = [
  {
    id: 3,
    liability: 'PARTIAL',
    liabilityPercent: 50,
    approvedAmount: inr('80000.00'),
    reserveAmount: inr('35000.00'),
    reserveReason: 'Shared fault: 50% liability, net of excess',
    acknowledgedWarnings: [],
    notes: 'Police report records both drivers as partly at fault.',
    createdBy: { id: 2, name: 'Vikram Mehta' },
    createdAt: '2026-11-12T09:30:00Z',
  },
]
```

In `ClaimPage.test.tsx`, import `demoAssessments`, and add `http.get('/api/v1/claims/12/assessments', () => HttpResponse.json(demoAssessments))` to `serveClaim` **and** to the `server.use(...)` of `keeps the claim usable when estimates fail to load`. Add:

```tsx
  it('shows the current assessment', async () => {
    serveClaim()
    renderClaimPage()

    expect(await screen.findByText('Partial · 50% liability')).toBeInTheDocument()
    expect(screen.getByText('₹80,000')).toBeInTheDocument()
    expect(screen.getByText('Police report records both drivers as partly at fault.')).toBeInTheDocument()
  })
```

In `StageChange.test.tsx`, add `http.get('/api/v1/claims/12/assessments', () => HttpResponse.json([]))` to `serve`.

Run: `cd frontend && npm test`

Expected: FAIL. The type check of `testFixtures.ts` fails (`Assessment` isn't exported), and the new test can't find "Partial · 50% liability".

- [ ] **Step 2: Labels, query and panel**

In `labels.ts`, add:

```ts
export type Liability = Schemas['AssessmentResponse']['liability']

export const liabilityLabel: Record<Liability, string> = { ACCEPT: 'Accept', PARTIAL: 'Partial', DECLINE: 'Decline' }
```

In `api.ts`, add:

```ts
export type Assessment = components['schemas']['AssessmentResponse']

/** Newest first: the first one is the current assessment. */
export function useAssessments(claimId: number) {
  return useQuery({
    queryKey: ['claim', claimId, 'assessments'],
    queryFn: ({ signal }) => getJson<Assessment[]>(`/api/v1/claims/${claimId}/assessments`, signal),
  })
}
```

Create `frontend/src/features/claim/AssessmentsPanel.tsx`:

```tsx
import { Alert, Badge, Button, Group, Loader, SimpleGrid, Stack, Text } from '@mantine/core'
import { formatDateTime, formatMoney } from '../../shared/format'
import { liabilityLabel } from '../../shared/labels'
import { Field, Panel } from '../../shared/Panel'
import { useAssessments, type ClaimDetail } from './api'

/** The adjuster's current decision on the claim, with earlier ones listed underneath (assessments are append-only). */
export function AssessmentsPanel({ claim }: { claim: ClaimDetail }) {
  const assessments = useAssessments(claim.id)
  const [current, ...earlier] = assessments.data ?? []

  return (
    <Panel title="Assessment">
      {assessments.isPending && <Loader size="sm" aria-label="Loading assessments" />}
      {assessments.isError && (
        <Alert color="red" variant="light" title="Couldn't load assessments">
          <Button size="xs" variant="light" onClick={() => void assessments.refetch()}>
            Retry
          </Button>
        </Alert>
      )}
      {assessments.isSuccess && !current && (
        <Text size="sm" c="dimmed">
          No assessment yet
        </Text>
      )}
      {current && (
        <Stack gap="xs">
          <Group gap="xs">
            <Badge variant="light">
              {liabilityLabel[current.liability]} · {current.liabilityPercent}% liability
            </Badge>
            <Text size="xs" c="dimmed">
              {current.createdBy.name} · {formatDateTime(current.createdAt)}
            </Text>
          </Group>
          <SimpleGrid cols={2}>
            <Field label="Approved repair cost">{formatMoney(current.approvedAmount)}</Field>
            <Field label="Reserve set to">{formatMoney(current.reserveAmount)}</Field>
          </SimpleGrid>
          {current.reserveReason && <Text size="sm">Reserve: {current.reserveReason}</Text>}
          {current.notes && <Text size="sm">{current.notes}</Text>}
          {earlier.map((assessment) => (
            <Text key={assessment.id} size="xs" c="dimmed">
              Earlier: {liabilityLabel[assessment.liability]} {assessment.liabilityPercent}%, reserve{' '}
              {formatMoney(assessment.reserveAmount)} · {assessment.createdBy.name} ·{' '}
              {formatDateTime(assessment.createdAt)}
            </Text>
          ))}
        </Stack>
      )}
    </Panel>
  )
}
```

In `ClaimPage.tsx`, import `AssessmentsPanel` and add `<AssessmentsPanel claim={data} />` between `<EstimatesPanel …/>` and `<HistoryPanel …/>`.

- [ ] **Step 3: Run tests, build and lint**

Run: `cd frontend && npm test && npm run build && ./node_modules/.bin/oxlint`

Expected: `Tests  32 passed (32)`, `✓ built in …`, lint exit code 0.

- [ ] **Step 4: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add frontend JOURNAL.md
git commit -m "Add assessment panel"
```

---

### Task 4: Record-assessment dialog

**Files:**
- Create: `frontend/src/features/claim/ConflictAlert.tsx` (extracted from `StageDialog`)
- Modify: `frontend/src/features/claim/StageDialog.tsx` (use `ConflictAlert`)
- Modify: `frontend/src/features/claim/api.ts` (`useRecordAssessment`, `AssessmentRequest`)
- Create: `frontend/src/features/claim/AssessmentDialog.tsx`
- Modify: `frontend/src/features/claim/AssessmentsPanel.tsx` ("Record assessment" button)
- Create: `frontend/src/features/claim/RecordAssessment.test.tsx`

**Interfaces:**
- **Consumes:** `POST /claims/{id}/assessments` (Task 2), and `claimQuery` and `useAssessments`.
- **Produces:**
  - `<ConflictAlert problem onReload />`, shared by both dialogs.
  - `useRecordAssessment(claimId)`. On success it writes the returned claim into `['claim', id]` and refreshes `['claim', id, 'assessments']`.

- [ ] **Step 1: Write the failing tests**

Create `frontend/src/features/claim/RecordAssessment.test.tsx`:

```tsx
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import type { Assessment } from './api'
import { ClaimPage } from './ClaimPage'
import { demoClaim } from './testFixtures'

const inr = (amount: string) => ({ amount, currency: 'INR' })

function serve(assessments: () => Assessment[] = () => []) {
  server.use(
    http.get('/api/v1/claims/12', () => HttpResponse.json(demoClaim)),
    http.get('/api/v1/claims/12/estimates', () => HttpResponse.json([])),
    http.get('/api/v1/claims/12/history', () => HttpResponse.json([])),
    http.get('/api/v1/claims/12/assessments', () => HttpResponse.json(assessments())),
  )
}

async function openForm() {
  const user = userEvent.setup()
  renderWithProviders(
    <Routes>
      <Route path="/claims/:claimId" element={<ClaimPage />} />
    </Routes>,
    { route: '/claims/12' },
  )
  await user.click(await screen.findByRole('button', { name: 'Record assessment' }))
  return { user, dialog: await screen.findByRole('dialog') }
}

const estimateWarning = 'Latest estimate exceeds the reserve by ₹15,000'

describe('Recording an assessment', () => {
  it('records an accepted assessment with a new reserve', async () => {
    let sent: unknown = null
    let saved: Assessment[] = []
    serve(() => saved)
    server.use(
      http.post('/api/v1/claims/12/assessments', async ({ request }) => {
        sent = await request.json()
        saved = [
          {
            id: 1,
            liability: 'ACCEPT',
            liabilityPercent: 100,
            approvedAmount: inr('85000.00'),
            reserveAmount: inr('85000.00'),
            reserveReason: 'Revised estimate',
            acknowledgedWarnings: ['ESTIMATE_EXCEEDS_RESERVE'],
            notes: null,
            createdBy: { id: 1, name: 'Ananya Rao' },
            createdAt: '2026-12-16T10:00:00Z',
          },
        ]
        return HttpResponse.json({ ...demoClaim, version: 1 }, { status: 201 })
      }),
    )

    const { user, dialog } = await openForm()
    expect(within(dialog).getByLabelText(/Approved repair cost/)).toHaveValue('85000.00')
    const reserve = within(dialog).getByLabelText(/New reserve/)
    expect(reserve).toHaveValue('70000.00')
    await user.clear(reserve)
    await user.type(reserve, '85000.00')
    await user.type(within(dialog).getByLabelText(/Reason for the reserve change/), 'Revised estimate')
    await user.click(within(dialog).getByRole('checkbox', { name: estimateWarning }))
    await user.click(within(dialog).getByRole('button', { name: 'Record assessment' }))

    expect(await screen.findByText('Accept · 100% liability')).toBeInTheDocument()
    expect(sent).toEqual({
      liability: 'ACCEPT',
      liabilityPercent: null,
      approvedAmount: '85000.00',
      reserveAmount: '85000.00',
      reserveReason: 'Revised estimate',
      acknowledgedWarnings: ['ESTIMATE_EXCEEDS_RESERVE'],
      notes: null,
      version: 0,
    })
  })

  it('needs every warning acknowledged, but not information', async () => {
    serve()
    const { user, dialog } = await openForm()
    const submit = within(dialog).getByRole('button', { name: 'Record assessment' })

    expect(submit).toBeDisabled()
    expect(within(dialog).queryByRole('checkbox', { name: 'Excess applies: ₹5,000' })).not.toBeInTheDocument()
    await user.click(within(dialog).getByRole('checkbox', { name: estimateWarning }))
    expect(submit).toBeEnabled()
  })

  it('asks for the share when liability is partial', async () => {
    let sent: { liability?: string; liabilityPercent?: number } | null = null
    serve()
    server.use(
      http.post('/api/v1/claims/12/assessments', async ({ request }) => {
        sent = (await request.json()) as { liability: string; liabilityPercent: number }
        return HttpResponse.json({ ...demoClaim, version: 1 }, { status: 201 })
      }),
    )

    const { user, dialog } = await openForm()
    await user.click(within(dialog).getByRole('radio', { name: 'Partial' }))
    expect(within(dialog).getByLabelText(/Liability share/)).toHaveValue('50')
    await user.click(within(dialog).getByRole('checkbox', { name: estimateWarning }))
    await user.click(within(dialog).getByRole('button', { name: 'Record assessment' }))

    await waitFor(() => expect(sent).toMatchObject({ liability: 'PARTIAL', liabilityPercent: 50 }))
  })

  it('keeps the form when someone else changed the claim', async () => {
    serve()
    server.use(
      http.post('/api/v1/claims/12/assessments', () =>
        HttpResponse.json(
          {
            title: 'Conflict',
            status: 409,
            code: 'STALE_VERSION',
            detail: 'This claim was changed since you opened it',
            changedBy: 'Vikram Mehta',
            changedAt: '2026-12-16T08:32:00Z',
          },
          { status: 409, headers: { 'Content-Type': 'application/problem+json' } },
        ),
      ),
    )

    const { user, dialog } = await openForm()
    await user.type(within(dialog).getByLabelText(/Notes/), 'Checked photos')
    await user.click(within(dialog).getByRole('checkbox', { name: estimateWarning }))
    await user.click(within(dialog).getByRole('button', { name: 'Record assessment' }))

    expect(await within(dialog).findByText(/Changed by Vikram Mehta/)).toBeInTheDocument()
    expect(within(dialog).getByLabelText(/Notes/)).toHaveValue('Checked photos')
  })
})
```

Run: `cd frontend && npm test`

Expected: FAIL. No "Record assessment" button exists, so all 4 tests time out at `findByRole('button', { name: 'Record assessment' })`.

- [ ] **Step 2: Shared conflict alert**

Create `frontend/src/features/claim/ConflictAlert.tsx`:

```tsx
import { Alert, Button, Text } from '@mantine/core'
import type { ProblemDetail } from '../../api/client'
import { formatDateTime } from '../../shared/format'

/** Shown inside a dialog when the claim changed since it was opened (409 STALE_VERSION). Typed input stays. */
export function ConflictAlert({ problem, onReload }: { problem: ProblemDetail | undefined; onReload: () => void }) {
  return (
    <Alert color="orange" title="This claim was changed since you opened it">
      <Text size="sm">
        Changed by {String(problem?.changedBy ?? 'someone else')}
        {problem?.changedAt ? ` at ${formatDateTime(String(problem.changedAt))}` : ''}. Reload to see the latest
        version. What you typed is kept.
      </Text>
      <Button size="xs" mt="xs" onClick={onReload}>
        Reload claim
      </Button>
    </Alert>
  )
}
```

In `StageDialog.tsx`:
- Replace the whole `{conflict && ( <Alert color="orange" …> … </Alert> )}` block with `{conflict && <ConflictAlert problem={conflict.problem} onReload={() => void reload()} />}`.
- Add `import { ConflictAlert } from './ConflictAlert'`.
- Remove `formatDateTime` from the format import, and `Text` from the Mantine import if no longer used.

Run: `cd frontend && npm test -- StageChange`. Expected: the 4 stage-dialog tests still pass.

- [ ] **Step 3: The mutation**

In `api.ts`, add:

```ts
export type AssessmentRequest = components['schemas']['AssessmentRequest']

/** Records an assessment. The response is the updated claim (new reserve, version, warnings and stages). */
export function useRecordAssessment(claimId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: AssessmentRequest) =>
      sendJson<ClaimDetail>('POST', `/api/v1/claims/${claimId}/assessments`, request),
    onSuccess: (claim) => {
      queryClient.setQueryData(claimQuery(claimId).queryKey, claim)
      void queryClient.invalidateQueries({ queryKey: ['claim', claimId, 'assessments'] })
    },
  })
}
```

- [ ] **Step 4: The dialog**

Create `frontend/src/features/claim/AssessmentDialog.tsx`:

```tsx
import { Alert, Button, Checkbox, Group, Modal, NumberInput, SegmentedControl, Stack, TextInput, Textarea } from '@mantine/core'
import { useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '../../api/client'
import { formatMoney } from '../../shared/format'
import { liabilityLabel, type Liability } from '../../shared/labels'
import { claimQuery, useRecordAssessment, type ClaimDetail } from './api'
import { ConflictAlert } from './ConflictAlert'

/**
 * Records the adjuster's decision (design.md section 2.5). The claim version is captured when the dialog opens.
 * Every warning (not information) must be ticked; a changed reserve needs a reason.
 */
export function AssessmentDialog({ claim, onClose }: { claim: ClaimDetail; onClose: () => void }) {
  const queryClient = useQueryClient()
  const record = useRecordAssessment(claim.id)
  const [version, setVersion] = useState(claim.version)
  const [liability, setLiability] = useState<Liability>('ACCEPT')
  const [percent, setPercent] = useState<string | number>(50)
  const [approved, setApproved] = useState(claim.money.latestEstimate?.amount ?? '0.00')
  const [reserve, setReserve] = useState(claim.money.reserve.amount)
  const [reserveReason, setReserveReason] = useState('')
  const [acknowledged, setAcknowledged] = useState<string[]>([])
  const [notes, setNotes] = useState('')

  const toAcknowledge = claim.warnings.filter((warning) => warning.severity === 'WARNING')
  const reserveChanged = Number(reserve) !== Number(claim.money.reserve.amount)
  const share = Number(percent)
  const conflict = record.error instanceof ApiError && record.error.code === 'STALE_VERSION' ? record.error : null
  const otherError = record.error && !conflict ? record.error : null
  const canSubmit =
    !record.isPending &&
    !conflict &&
    (liability !== 'PARTIAL' || (Number.isInteger(share) && share >= 1 && share <= 99)) &&
    (liability === 'DECLINE' || approved.trim() !== '') &&
    reserve.trim() !== '' &&
    (!reserveChanged || reserveReason.trim() !== '') &&
    toAcknowledge.every((warning) => acknowledged.includes(warning.code))

  async function reload() {
    const fresh = await queryClient.fetchQuery({ ...claimQuery(claim.id), staleTime: 0 })
    setVersion(fresh.version)
    record.reset()
  }

  function submit() {
    record.mutate(
      {
        liability,
        liabilityPercent: liability === 'PARTIAL' ? share : null,
        approvedAmount: liability === 'DECLINE' ? '0.00' : approved.trim(),
        reserveAmount: reserve.trim(),
        reserveReason: reserveReason.trim() === '' ? null : reserveReason.trim(),
        acknowledgedWarnings: acknowledged,
        notes: notes.trim() === '' ? null : notes.trim(),
        version,
      },
      { onSuccess: onClose },
    )
  }

  return (
    <Modal opened onClose={onClose} title={`Record assessment for ${claim.number}`} size="lg">
      <Stack>
        <SegmentedControl
          value={liability}
          onChange={(value) => setLiability(value as Liability)}
          data={(['ACCEPT', 'PARTIAL', 'DECLINE'] as const).map((value) => ({ value, label: liabilityLabel[value] }))}
        />
        {liability === 'PARTIAL' && (
          <NumberInput label="Liability share (%)" min={1} max={99} value={percent} onChange={setPercent} required />
        )}
        <Group grow align="flex-start">
          {liability !== 'DECLINE' && (
            <TextInput
              label="Approved repair cost"
              value={approved}
              onChange={(event) => setApproved(event.currentTarget.value)}
              required
            />
          )}
          <TextInput
            label="New reserve"
            description={`Currently ${formatMoney(claim.money.reserve)}, paid ${formatMoney(claim.money.paid)}`}
            value={reserve}
            onChange={(event) => setReserve(event.currentTarget.value)}
            required
          />
        </Group>
        {reserveChanged && (
          <Textarea
            label="Reason for the reserve change"
            value={reserveReason}
            onChange={(event) => setReserveReason(event.currentTarget.value)}
            required
            autosize
          />
        )}
        {toAcknowledge.length > 0 && (
          <Checkbox.Group label="I have seen these warnings" value={acknowledged} onChange={setAcknowledged} required>
            <Stack gap={4} mt={4}>
              {toAcknowledge.map((warning) => (
                <Checkbox
                  key={warning.code}
                  value={warning.code}
                  label={warning.amount ? `${warning.message} ${formatMoney(warning.amount)}` : warning.message}
                />
              ))}
            </Stack>
          </Checkbox.Group>
        )}
        <Textarea label="Notes (optional)" value={notes} onChange={(event) => setNotes(event.currentTarget.value)} autosize />
        {conflict && <ConflictAlert problem={conflict.problem} onReload={() => void reload()} />}
        {otherError && (
          <Alert color="red" variant="light">
            {otherError.message}
          </Alert>
        )}
        <Group justify="flex-end">
          <Button variant="default" onClick={onClose}>
            Cancel
          </Button>
          <Button onClick={submit} disabled={!canSubmit} loading={record.isPending}>
            Record assessment
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}
```

- [ ] **Step 5: The button that opens it**

In `AssessmentsPanel.tsx`:
- Add `import { useState } from 'react'` and `import { AssessmentDialog } from './AssessmentDialog'`.
- At the top of the component, add `const [recording, setRecording] = useState(false)` and `const canRecord = claim.status === 'UNDER_REVIEW' || claim.status === 'AWAITING_INFO'`.
- Just before `</Panel>`, add:

```tsx
      {canRecord && (
        <Button size="xs" variant="light" mt="sm" onClick={() => setRecording(true)}>
          Record assessment
        </Button>
      )}
      {recording && <AssessmentDialog claim={claim} onClose={() => setRecording(false)} />}
```

- [ ] **Step 6: Run tests, build and lint**

Run: `cd frontend && npm test && npm run build && ./node_modules/.bin/oxlint`

Expected: `Tests  36 passed (36)`, `✓ built in …`, lint exit code 0.

- [ ] **Step 7: Run the demo flow in the browser**

```bash
docker compose down -v && docker compose up -d --wait     # fresh sample data
(cd backend && ./mvnw spring-boot:run)    # terminal 1
(cd frontend && npm run dev)              # terminal 2
```

As **Ananya Rao**, on http://localhost:5173/claims/12 (MC-2026-0012):

1. **Record assessment:** Accept. The approved amount is pre-filled with 85000.00. Set the new reserve to 85000.00 with the reason "Revised estimate after strip-down". Tick the estimate warning. Record.
   - Expected: the panel shows "Accept · 100% liability", the reserve is ₹85,000, the estimate warning is gone (only the excess note is left), and **Approve is now enabled**.
2. **Approve,** optionally adding a note.
3. **Settle.** The payment is pre-filled with **80000.00** (₹85,000 − ₹5,000 excess). Confirm.
   - Expected: Settled, outstanding ₹0.
4. **Close.** Expected: reserve ₹80,000, outstanding and potential ₹0. The history shows every step with Ananya Rao's name.

Stop both processes.

- [ ] **Step 8: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add frontend JOURNAL.md
git commit -m "Add record-assessment dialog and share the conflict alert"
```
