# Slice 6: Caseload and Workload — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The adjuster's starting point. A caseload list of their claims with search, filters, sorting and paging, plus a workload strip with counts per stage and money totals per currency. Clicking a claim opens it. This replaces the placeholder home page.

**Architecture:**
- **List query:** a read-only SQL query (`CaseloadQuery`, NamedParameterJdbcTemplate) returns one page of claims. Outstanding and potential are computed in SQL, so the list can sort by them across all claims. A second query returns the workload counts and per-currency totals.
- **Warning count:** worked out in Java for each row on the page with the existing `CoverageChecker`, from data the same query already returns. The coverage rules aren't duplicated in SQL.
- **Frontend:** the caseload page keeps every filter, the sort and the page in the URL, and the data in TanStack Query. The query keys include the current adjuster, so switching adjuster reloads "my claims".

**Tech stack:** as before. **No new dependencies.** Checked before writing this plan:
- **Mantine:** `Pagination`, `MultiSelect`, `Select`, `Table` and `UnstyledButton` exist.
- **Mantine hooks:** `useDebouncedValue` and `useInterval` exist.
- **React Router:** `useSearchParams` exists.
- **Postgres:** a query using `left join lateral`, `ilike` and `greatest` ran correctly on the sample data.

## Global constraints

- **`GET /api/v1/claims` parameters** (design.md section 5):
  - `assignedTo=me|all` (default `me`)
  - `status=…` (comma-separated; absent means every stage)
  - `type=MOTOR|PROPERTY`
  - `q` (case-insensitive "contains" on claim number or claimant name)
  - `sort=<field>,<asc|desc>`, where the field is `age`, `outstanding`, `potential` or `incidentDate` (default `age,desc`, longest-waiting first)
  - `page` (from 0)
  - `size` (1–100, default 20)

  Invalid values give 400 `VALIDATION_FAILED`.
- **Each row** has id, number, claimant name, type, status, incident date, **age in days**, assigned adjuster, outstanding, potential (each with its currency), and warning count.
- **`GET /api/v1/claims/workload?assignedTo=me|all`:** the claim count for every stage (zero-filled, in lifecycle order), and outstanding, potential and claim count **per currency**, INR first. Currencies are never added together.
- **Exposure rules in SQL:** outstanding and potential follow `Exposure` exactly. Both are zero for Declined and Closed claims, and neither goes below zero.
- **Way of working:** each task adds its journal entry before asking to commit.

## Decisions made in this plan (confirm or change before Task 1)

1. **The caseload and workload are read-only SQL queries that join `claim`, `policy`, `adjuster` and the latest `repair_estimate` directly.** This is the one documented exception to "a module only reads its own tables": sorting and totalling by computed exposure across all claims needs one query. Writes still go only through the owning modules. Task 2 notes this in design.md section 3.
2. **The exposure formula now exists twice:** `Exposure.java` for a single claim, and SQL for lists. A test compares the two on all 25 sample claims (outstanding, potential and warning count), so they can't drift apart unnoticed.
3. **The warning count only counts Warnings,** not information like "Excess applies". It's computed with the existing `CoverageChecker`, so the coverage rules exist only once.
4. **Default view:** **my** claims, in the **active** stages (Closed and Declined are hidden until chosen in the stage filter), **longest-waiting first**. Every filter, the sort and the page live in the URL, so a view can be bookmarked or shared and the browser's Back button returns to it. Only non-default values appear in the URL.
5. **The workload strip ignores the stage, type and search filters.** It always shows the adjuster's whole caseload (or everyone's, with All), so the totals don't jump around while filtering.
6. **Search runs 300 ms after typing stops.**
7. **After any change to a claim (a stage move or an assessment), the caseload and workload refresh.**

---

### Task 1: Caseload list endpoint

**Files:**
- Modify: `backend/src/test/java/com/protectyou/workbench/TestData.java` (`claimant`, `type`, `reportedAt`, `incidentDate`, `currency`)
- Create: `backend/src/main/java/com/protectyou/workbench/claims/CaseloadFilter.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/CaseloadRow.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/CaseloadQuery.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimSummaryResponse.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/CaseloadPageResponse.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/CaseloadService.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimController.java` (`GET /api/v1/claims`)
- Create: `backend/src/test/java/com/protectyou/workbench/claims/CaseloadApiTest.java`

**Interfaces:**
- **Produces:**
  - `GET /api/v1/claims` returns `CaseloadPageResponse {items: ClaimSummaryResponse[], page, size, totalItems, totalPages}`.
  - Each `ClaimSummaryResponse` is `{id, number, claimantName, type, status, incidentDate, ageDays, assignedAdjuster {id,name}, outstanding, potential, warningCount}`.
  - `CaseloadQuery.OUTSTANDING` and `CaseloadQuery.POTENTIAL`, the SQL expressions Task 2 reuses.
  - `CaseloadService.assignee(CurrentAdjuster, String)` and `CaseloadService.money(BigDecimal, String)`, which Task 2 reuses.

- [ ] **Step 1: Let tests shape claims for the caseload**

In `TestData.java`, add to `ClaimSpec` these fields:

```java
		private String type = "MOTOR";
		private String claimant = "Test Claimant";
		private String reportedAt = "2026-12-02T14:00:00Z";
```

and these setters:

```java
		public ClaimSpec type(String value) {
			type = value;
			return this;
		}

		public ClaimSpec claimant(String value) {
			claimant = value;
			return this;
		}

		public ClaimSpec reportedAt(String isoInstant) {
			reportedAt = isoInstant;
			return this;
		}

		public ClaimSpec incidentDate(String isoDate) {
			incidentDate = isoDate;
			return this;
		}

		/** The claim's and its policy's currency. */
		public ClaimSpec currency(String value) {
			currency = value;
			return this;
		}
```

Replace the claim insert in `insert(ClaimSpec spec)` with the version below. No existing test reads `reported_at`, so the fixed default is safe.

```java
		return jdbc.queryForObject("""
				insert into claim (number, type, status, market, currency, policy_id, assigned_adjuster_id, repairer_id,
				                   claimant_name, incident_date, incident_location, loss_type, incident_description,
				                   reported_at, reserve_amount, paid_amount, updated_by)
				values (?, ?, ?, 'IN_NORTH', ?, ?, ?, ?, ?, ?::date, 'Test Road', ?, 'Test incident',
				        ?::timestamptz, ?::numeric, ?::numeric, ?)
				returning id""", Long.class,
				"MC-TEST-" + n, spec.type, spec.status, spec.currency, policyId, spec.adjusterId, spec.repairerId,
				spec.claimant, spec.incidentDate, spec.lossType, spec.reportedAt, spec.reserve, spec.paid, spec.updatedBy);
```

- [ ] **Step 2: Write the failing API tests**

Create `backend/src/test/java/com/protectyou/workbench/claims/CaseloadApiTest.java`:

```java
package com.protectyou.workbench.claims;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.protectyou.workbench.IntegrationTest;
import com.protectyou.workbench.TestData;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class CaseloadApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	long ananya;
	long vikram;

	@BeforeEach
	void setUp() {
		ananya = data.adjuster("Ananya Test");
		vikram = data.adjuster("Vikram Test");
	}

	@Test
	void listsOnlyMyClaimsByDefault() throws Exception {
		data.insert(data.claimFor(ananya).claimant("Rohan Iyer"));
		data.insert(data.claimFor(vikram).claimant("Someone Else"));

		list("").andExpect(status().isOk())
				.andExpect(jsonPath("$.items[*].claimantName").value(contains("Rohan Iyer")))
				.andExpect(jsonPath("$.items[0].assignedAdjuster.name").value("Ananya Test"))
				.andExpect(jsonPath("$.totalItems").value(1));
	}

	@Test
	void listsEveryonesClaimsWhenAskedFor() throws Exception {
		data.insert(data.claimFor(ananya));
		data.insert(data.claimFor(vikram));

		list("assignedTo=all").andExpect(jsonPath("$.totalItems").value(2));
	}

	@Test
	void filtersByStage() throws Exception {
		data.insert(data.claimFor(ananya).status("UNDER_REVIEW"));
		data.insert(data.claimFor(ananya).status("AWAITING_INFO"));
		data.insert(data.claimFor(ananya).status("CLOSED").reserve("0.00"));

		list("status=AWAITING_INFO,CLOSED")
				.andExpect(jsonPath("$.items[*].status").value(containsInAnyOrder("AWAITING_INFO", "CLOSED")));
	}

	@Test
	void filtersByType() throws Exception {
		data.insert(data.claimFor(ananya).type("MOTOR"));
		data.insert(data.claimFor(ananya).type("PROPERTY").claimant("Farhan Shaikh"));

		list("type=PROPERTY").andExpect(jsonPath("$.items[*].claimantName").value(contains("Farhan Shaikh")));
	}

	@Test
	void searchesClaimantNamesAndNumbersIgnoringCase() throws Exception {
		data.insert(data.claimFor(ananya).claimant("Rohan Iyer"));
		data.insert(data.claimFor(ananya).claimant("Kavita Sharma"));

		list("q=iyer").andExpect(jsonPath("$.items[*].claimantName").value(contains("Rohan Iyer")));
		list("q=mc-test").andExpect(jsonPath("$.totalItems").value(2));
	}

	@Test
	void listsLongestWaitingFirstByDefault() throws Exception {
		data.insert(data.claimFor(ananya).claimant("Newest").reportedAt("2026-12-10T10:00:00Z"));
		data.insert(data.claimFor(ananya).claimant("Oldest").reportedAt("2026-11-01T10:00:00Z"));
		data.insert(data.claimFor(ananya).claimant("Middle").reportedAt("2026-12-01T10:00:00Z"));

		list("").andExpect(jsonPath("$.items[*].claimantName").value(contains("Oldest", "Middle", "Newest")));
	}

	@Test
	void showsHowManyDaysEachClaimHasWaited() throws Exception {
		String threeDaysAgo = Instant.now().minus(Duration.ofDays(3)).minus(Duration.ofHours(1)).toString();
		data.insert(data.claimFor(ananya).reportedAt(threeDaysAgo));

		list("").andExpect(jsonPath("$.items[0].ageDays").value(3));
	}

	@Test
	void sortsByOutstanding() throws Exception {
		data.insert(data.claimFor(ananya).reserve("10000.00"));
		data.insert(data.claimFor(ananya).reserve("50000.00"));
		data.insert(data.claimFor(ananya).reserve("30000.00"));

		list("sort=outstanding,desc")
				.andExpect(jsonPath("$.items[*].outstanding.amount").value(contains("50000.00", "30000.00", "10000.00")));
	}

	@Test
	void sortsByPotential() throws Exception {
		// limit ₹5,00,000 − excess ₹5,000 − paid
		data.insert(data.claimFor(ananya).reserve("10000.00").paid("0.00"));
		data.insert(data.claimFor(ananya).reserve("110000.00").paid("100000.00"));
		data.insert(data.claimFor(ananya).reserve("60000.00").paid("50000.00"));

		list("sort=potential,asc")
				.andExpect(jsonPath("$.items[*].potential.amount").value(contains("395000.00", "445000.00", "495000.00")));
	}

	@Test
	void sortsByIncidentDate() throws Exception {
		data.insert(data.claimFor(ananya).claimant("B").incidentDate("2026-11-20"));
		data.insert(data.claimFor(ananya).claimant("A").incidentDate("2026-11-10"));

		list("sort=incidentDate,asc").andExpect(jsonPath("$.items[*].claimantName").value(contains("A", "B")));
	}

	@Test
	void pagesResults() throws Exception {
		for (int i = 0; i < 5; i++) {
			data.insert(data.claimFor(ananya));
		}

		list("size=2&page=1")
				.andExpect(jsonPath("$.items.length()").value(2))
				.andExpect(jsonPath("$.page").value(1))
				.andExpect(jsonPath("$.size").value(2))
				.andExpect(jsonPath("$.totalItems").value(5))
				.andExpect(jsonPath("$.totalPages").value(3));
	}

	@Test
	void countsWarningsButNotInformation() throws Exception {
		long repairer = data.repairer("Sharma Test Works");
		long claimId = data.insert(data.claimFor(ananya).repairer(repairer));
		data.estimate(claimId, repairer, "85000.00", "2026-12-09T14:30:00+05:30");

		// ESTIMATE_EXCEEDS_RESERVE counts; EXCESS_APPLIES is information and doesn't.
		list("").andExpect(jsonPath("$.items[0].warningCount").value(1));
	}

	@Test
	void refusesAnUnknownSortField() throws Exception {
		list("sort=claimant,asc")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors[0].field").value("sort"));
	}

	private ResultActions list(String query) throws Exception {
		return mockMvc.perform(get("/api/v1/claims?" + query).header("X-Adjuster-Id", ananya));
	}
}
```

- [ ] **Step 3: Run them and confirm they fail**

Run: `cd backend && ./mvnw -q test -Dtest=CaseloadApiTest`

Expected: FAIL. All 13 tests fail, because `GET /api/v1/claims` isn't mapped and returns 404.

- [ ] **Step 4: The filter, the row and the query**

Create `backend/src/main/java/com/protectyou/workbench/claims/CaseloadFilter.java`:

```java
package com.protectyou.workbench.claims;

import java.util.List;

/**
 * A validated caseload request. assigneeId and type are null when not filtered; search is null when blank.
 * sortExpression comes from CaseloadQuery.SORTS, never from request text.
 */
record CaseloadFilter(
		Long assigneeId,
		List<ClaimStatus> statuses,
		ClaimType type,
		String search,
		String sortExpression,
		boolean descending,
		int page,
		int size) {
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/CaseloadRow.java`:

```java
package com.protectyou.workbench.claims;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import com.protectyou.workbench.policies.CoverType;
import com.protectyou.workbench.policies.LossType;
import com.protectyou.workbench.policies.PolicyStatus;

/** One caseload row as the SQL returns it: claim, adjuster, the policy facts the warnings need, exposure. */
record CaseloadRow(
		long id,
		String number,
		String claimantName,
		ClaimType type,
		ClaimStatus status,
		String currency,
		LocalDate incidentDate,
		Instant reportedAt,
		LossType lossType,
		BigDecimal reserve,
		long adjusterId,
		String adjusterName,
		PolicyStatus policyStatus,
		LocalDate policyStart,
		LocalDate policyEnd,
		CoverType coverType,
		BigDecimal limit,
		BigDecimal excess,
		BigDecimal latestEstimate,
		BigDecimal outstanding,
		BigDecimal potential) {
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/CaseloadQuery.java`:

```java
package com.protectyou.workbench.claims;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import com.protectyou.workbench.policies.CoverType;
import com.protectyou.workbench.policies.LossType;
import com.protectyou.workbench.policies.PolicyStatus;

/**
 * Read-only SQL for the caseload. It joins the claim, policy, adjuster and latest estimate tables directly: the one
 * documented exception to "a module reads only its own tables" (design.md section 3), because sorting and totalling
 * by exposure across all claims needs one query. OUTSTANDING and POTENTIAL mirror Exposure.java; SampleDataTest
 * compares them on every sample claim.
 */
@Component
class CaseloadQuery {

	static final String OUTSTANDING = "case when c.status in ('DECLINED', 'CLOSED') then 0 "
			+ "else greatest(c.reserve_amount - c.paid_amount, 0) end";

	static final String POTENTIAL = "case when c.status in ('DECLINED', 'CLOSED') then 0 "
			+ "else greatest(p.limit_amount - p.excess_amount - c.paid_amount, 0) end";

	/** The only sort expressions allowed; request text never reaches the SQL. */
	static final Map<String, String> SORTS = Map.of(
			"age", "(now() - c.reported_at)",
			"outstanding", OUTSTANDING,
			"potential", POTENTIAL,
			"incidentDate", "c.incident_date");

	private final NamedParameterJdbcTemplate jdbc;

	CaseloadQuery(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	List<CaseloadRow> page(CaseloadFilter filter) {
		MapSqlParameterSource params = new MapSqlParameterSource()
				.addValue("size", filter.size())
				.addValue("offset", filter.page() * filter.size());
		String sql = """
				select c.id, c.number, c.claimant_name, c.type, c.status, c.currency, c.incident_date, c.reported_at,
				       c.loss_type, c.reserve_amount, a.id as adjuster_id, a.name as adjuster_name,
				       p.status as policy_status, p.start_date, p.end_date, p.cover_type, p.limit_amount, p.excess_amount,
				       e.amount as latest_estimate, %s as outstanding, %s as potential
				from claim c
				join policy p on p.id = c.policy_id
				join adjuster a on a.id = c.assigned_adjuster_id
				left join lateral (select re.amount from repair_estimate re where re.claim_id = c.id
				                   order by re.received_at desc, re.id desc limit 1) e on true
				""".formatted(OUTSTANDING, POTENTIAL)
				+ where(filter, params)
				+ " order by " + filter.sortExpression() + (filter.descending() ? " desc" : " asc") + ", c.id"
				+ " limit :size offset :offset";
		return jdbc.query(sql, params, CaseloadQuery::row);
	}

	long count(CaseloadFilter filter) {
		MapSqlParameterSource params = new MapSqlParameterSource();
		Long total = jdbc.queryForObject("select count(*) from claim c" + where(filter, params), params, Long.class);
		return total == null ? 0 : total;
	}

	/** Only the filters that are present become conditions, so no typed-null parameters reach Postgres. */
	private static String where(CaseloadFilter filter, MapSqlParameterSource params) {
		List<String> conditions = new ArrayList<>();
		conditions.add("c.status in (:statuses)");
		params.addValue("statuses", filter.statuses().stream().map(Enum::name).toList());
		if (filter.assigneeId() != null) {
			conditions.add("c.assigned_adjuster_id = :assignee");
			params.addValue("assignee", filter.assigneeId());
		}
		if (filter.type() != null) {
			conditions.add("c.type = :type");
			params.addValue("type", filter.type().name());
		}
		if (filter.search() != null) {
			conditions.add("(c.number ilike :search or c.claimant_name ilike :search)");
			params.addValue("search", "%" + escapeLike(filter.search()) + "%");
		}
		return " where " + String.join(" and ", conditions);
	}

	/** Treat % and _ in the search text literally. */
	private static String escapeLike(String text) {
		return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

	private static CaseloadRow row(ResultSet rs, int rowNum) throws SQLException {
		return new CaseloadRow(
				rs.getLong("id"), rs.getString("number"), rs.getString("claimant_name"),
				ClaimType.valueOf(rs.getString("type")), ClaimStatus.valueOf(rs.getString("status")),
				rs.getString("currency").trim(), rs.getObject("incident_date", LocalDate.class),
				rs.getObject("reported_at", OffsetDateTime.class).toInstant(),
				LossType.valueOf(rs.getString("loss_type")), rs.getBigDecimal("reserve_amount"),
				rs.getLong("adjuster_id"), rs.getString("adjuster_name"),
				PolicyStatus.valueOf(rs.getString("policy_status")), rs.getObject("start_date", LocalDate.class),
				rs.getObject("end_date", LocalDate.class), CoverType.valueOf(rs.getString("cover_type")),
				rs.getBigDecimal("limit_amount"), rs.getBigDecimal("excess_amount"),
				rs.getBigDecimal("latest_estimate"), rs.getBigDecimal("outstanding"), rs.getBigDecimal("potential"));
	}
}
```

- [ ] **Step 5: Responses, service and endpoint**

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimSummaryResponse.java`:

```java
package com.protectyou.workbench.claims;

import java.time.LocalDate;

import com.protectyou.workbench.shared.MoneyResponse;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;

/** One caseload row. warningCount counts Warnings only, not information such as "Excess applies". */
public record ClaimSummaryResponse(
		long id,
		String number,
		String claimantName,
		ClaimType type,
		ClaimStatus status,
		LocalDate incidentDate,
		long ageDays,
		AdjusterResponse assignedAdjuster,
		MoneyResponse outstanding,
		MoneyResponse potential,
		int warningCount) {
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/CaseloadPageResponse.java`:

```java
package com.protectyou.workbench.claims;

import java.util.List;

public record CaseloadPageResponse(List<ClaimSummaryResponse> items, int page, int size, long totalItems, int totalPages) {
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/CaseloadService.java`:

```java
package com.protectyou.workbench.claims;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.policies.CoverageChecker;
import com.protectyou.workbench.policies.CoverageFacts;
import com.protectyou.workbench.policies.Severity;
import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.MoneyResponse;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;
import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;
import com.protectyou.workbench.shared.error.ValidationFailedException;

/** The adjuster's caseload: validates the request, runs CaseloadQuery, adds each row's age and warning count. */
@Service
@Transactional(readOnly = true)
public class CaseloadService {

	private final CaseloadQuery query;
	private final Clock clock;

	CaseloadService(CaseloadQuery query, Clock clock) {
		this.query = query;
		this.clock = clock;
	}

	public CaseloadPageResponse list(CurrentAdjuster adjuster, String assignedTo, List<ClaimStatus> statuses,
			ClaimType type, String search, String sort, int page, int size) {
		if (page < 0) {
			throw new ValidationFailedException("page", "Must be 0 or more");
		}
		if (size < 1 || size > 100) {
			throw new ValidationFailedException("size", "Must be between 1 and 100");
		}
		String[] sortParts = sort.split(",", 2);
		String sortExpression = CaseloadQuery.SORTS.get(sortParts[0]);
		String direction = sortParts.length == 1 ? "desc" : sortParts[1];
		if (sortExpression == null || !(direction.equals("asc") || direction.equals("desc"))) {
			throw new ValidationFailedException("sort",
					"Must be age, outstanding, potential or incidentDate, optionally followed by ,asc or ,desc");
		}

		CaseloadFilter filter = new CaseloadFilter(assignee(adjuster, assignedTo),
				statuses == null || statuses.isEmpty() ? List.of(ClaimStatus.values()) : statuses, type,
				search == null || search.isBlank() ? null : search.strip(), sortExpression, direction.equals("desc"),
				page, size);
		long total = query.count(filter);
		List<ClaimSummaryResponse> items = query.page(filter).stream().map(this::summary).toList();
		return new CaseloadPageResponse(items, page, size, total, (int) ((total + size - 1) / size));
	}

	/** The adjuster whose claims to show, or null for everyone's. */
	static Long assignee(CurrentAdjuster adjuster, String assignedTo) {
		return switch (assignedTo) {
			case "me" -> adjuster.id();
			case "all" -> null;
			default -> throw new ValidationFailedException("assignedTo", "Must be me or all");
		};
	}

	private ClaimSummaryResponse summary(CaseloadRow row) {
		String currency = row.currency();
		Money latestEstimate = row.latestEstimate() == null ? null : money(row.latestEstimate(), currency);
		int warningCount = (int) CoverageChecker.check(new CoverageFacts(row.policyStatus(), row.policyStart(),
				row.policyEnd(), row.coverType(), money(row.limit(), currency), money(row.excess(), currency),
				row.incidentDate(), row.lossType(), latestEstimate, money(row.reserve(), currency),
				row.status().isBeforeDecision()))
				.stream().filter(warning -> warning.severity() == Severity.WARNING).count();

		return new ClaimSummaryResponse(row.id(), row.number(), row.claimantName(), row.type(), row.status(),
				row.incidentDate(), Duration.between(row.reportedAt(), clock.instant()).toDays(),
				new AdjusterResponse(row.adjusterId(), row.adjusterName()),
				MoneyResponse.of(money(row.outstanding(), currency)), MoneyResponse.of(money(row.potential(), currency)),
				warningCount);
	}

	static Money money(BigDecimal amount, String currency) {
		return new Money(amount, currency);
	}
}
```

In `ClaimController.java`:
- Add the import `org.springframework.web.bind.annotation.RequestParam`.
- Add a `CaseloadService caseload` field. The constructor becomes `ClaimController(ClaimQueryService queries, ClaimCommandService commands, CaseloadService caseload)`.
- Add this method above `getClaim`:

```java
	/** The caseload (design.md section 5). Defaults: my claims, every stage, longest-waiting first, 20 per page. */
	@GetMapping
	CaseloadPageResponse listClaims(CurrentAdjuster adjuster,
			@RequestParam(defaultValue = "me") String assignedTo,
			@RequestParam(required = false) List<ClaimStatus> status,
			@RequestParam(required = false) ClaimType type,
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "age,desc") String sort,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return caseload.list(adjuster, assignedTo, status, type, q, sort, page, size);
	}
```

- [ ] **Step 6: Run the tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest=CaseloadApiTest`

Expected: `Tests run: 13, Failures: 0, Errors: 0`.

- [ ] **Step 7: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add backend JOURNAL.md
git commit -m "Add caseload list with filters, sorting, paging and warning counts"
```

---

### Task 2: Workload endpoint and the exposure consistency check

**Files:**
- Create: `backend/src/main/java/com/protectyou/workbench/claims/WorkloadResponse.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/CaseloadQuery.java` (`statusCounts`, `currencyTotals`)
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/CaseloadService.java` (`workload`)
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimController.java` (`GET /api/v1/claims/workload`)
- Create: `backend/src/test/java/com/protectyou/workbench/claims/WorkloadApiTest.java`
- Modify: `backend/src/test/java/com/protectyou/workbench/SampleDataTest.java` (SQL vs Java exposure on every sample claim)
- Modify: `contract/openapi.json`, `frontend/src/api/schema.ts` (regenerated)
- Modify: `docs/design.md` (section 3: the read-model exception; section 5: the caseload row fields)

**Interfaces:**
- **Consumes:** `CaseloadQuery.OUTSTANDING`, `CaseloadQuery.POTENTIAL`, `CaseloadService.assignee`, `CaseloadService.money` (Task 1).
- **Produces:** `GET /api/v1/claims/workload?assignedTo=me|all` returns `WorkloadResponse {byStatus: [{status, count}], totals: [{currency, claims, outstanding, potential}]}`.

- [ ] **Step 1: Write the failing tests**

Create `backend/src/test/java/com/protectyou/workbench/claims/WorkloadApiTest.java`:

```java
package com.protectyou.workbench.claims;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import com.protectyou.workbench.IntegrationTest;
import com.protectyou.workbench.TestData;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class WorkloadApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	long ananya;
	long vikram;

	@BeforeEach
	void setUp() {
		ananya = data.adjuster("Ananya Test");
		vikram = data.adjuster("Vikram Test");
	}

	@Test
	void countsEveryStageAndTotalsEachCurrencySeparately() throws Exception {
		data.insert(data.claimFor(ananya).reserve("70000.00"));
		data.insert(data.claimFor(ananya).status("AWAITING_INFO").reserve("30000.00").paid("10000.00"));
		data.insert(data.claimFor(ananya).currency("SGD").reserve("4200.00"));
		data.insert(data.claimFor(ananya).status("CLOSED").reserve("18000.00").paid("18000.00"));

		mockMvc.perform(get("/api/v1/claims/workload").header("X-Adjuster-Id", ananya))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.byStatus[*].status").value(contains(
						"OPEN", "UNDER_REVIEW", "AWAITING_INFO", "APPROVED", "DECLINED", "SETTLED", "CLOSED")))
				.andExpect(jsonPath("$.byStatus[*].count").value(contains(0, 2, 1, 0, 0, 0, 1)))
				.andExpect(jsonPath("$.totals[*].currency").value(contains("INR", "SGD")))
				.andExpect(jsonPath("$.totals[0].claims").value(3))
				.andExpect(jsonPath("$.totals[0].outstanding.amount").value("90000.00"))
				.andExpect(jsonPath("$.totals[0].potential.amount").value("980000.00"))
				.andExpect(jsonPath("$.totals[1].outstanding.amount").value("4200.00"))
				.andExpect(jsonPath("$.totals[1].outstanding.currency").value("SGD"));
	}

	@Test
	void showsOnlyMyWorkloadByDefault() throws Exception {
		data.insert(data.claimFor(ananya));
		data.insert(data.claimFor(vikram));

		mockMvc.perform(get("/api/v1/claims/workload").header("X-Adjuster-Id", ananya))
				.andExpect(jsonPath("$.totals[0].claims").value(1));
		mockMvc.perform(get("/api/v1/claims/workload?assignedTo=all").header("X-Adjuster-Id", ananya))
				.andExpect(jsonPath("$.totals[0].claims").value(2));
	}
}
```

In the INR totals above:
- **Outstanding:** ₹70,000 + (₹30,000 − ₹10,000) + ₹0 for the Closed claim = **₹90,000**.
- **Potential:** (₹5,00,000 − ₹5,000 − ₹0) + (₹5,00,000 − ₹5,000 − ₹10,000) + ₹0 for the Closed claim = **₹9,80,000**.
- **Claims:** 3 INR claims; the SGD claim is totalled on its own.

In `SampleDataTest.java`, add this test. Its imports (`List`, `Map`, `JsonPath`, `get`, `status`, `assertThat`) are already there.

```java
	@Test
	void caseloadAgreesWithTheClaimPageOnEverySampleClaim() throws Exception {
		String page = mockMvc.perform(get("/api/v1/claims?assignedTo=all&size=100").header("X-Adjuster-Id", 1))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		List<Map<String, Object>> rows = JsonPath.read(page, "$.items");
		assertThat(rows).hasSize(25);

		for (Map<String, Object> row : rows) {
			String detail = mockMvc.perform(get("/api/v1/claims/{id}", row.get("id")).header("X-Adjuster-Id", 1))
					.andReturn().getResponse().getContentAsString();
			String claim = (String) row.get("number");
			assertThat(JsonPath.<String>read(row, "$.outstanding.amount"))
					.as("outstanding of %s", claim).isEqualTo(JsonPath.read(detail, "$.money.outstanding.amount"));
			assertThat(JsonPath.<String>read(row, "$.potential.amount"))
					.as("potential of %s", claim).isEqualTo(JsonPath.read(detail, "$.money.potential.amount"));
			List<String> warnings = JsonPath.read(detail, "$.warnings[?(@.severity == 'WARNING')].code");
			assertThat(row.get("warningCount")).as("warnings of %s", claim).isEqualTo(warnings.size());
		}
	}
```

Run: `cd backend && ./mvnw -q test -Dtest='WorkloadApiTest,SampleDataTest'`

Expected: FAIL. Both workload tests fail because `/api/v1/claims/workload` has no handler: it's routed to `GET /{claimId}`, and "workload" isn't a number, so the response is 400. The new `SampleDataTest` test may already **pass**, since the list endpoint exists from Task 1. That's fine: it's a consistency guard, not test-first.

- [ ] **Step 2: Implement**

Create `backend/src/main/java/com/protectyou/workbench/claims/WorkloadResponse.java`:

```java
package com.protectyou.workbench.claims;

import java.util.List;

import com.protectyou.workbench.shared.MoneyResponse;

/** Counts for every stage (zero-filled, lifecycle order) and totals per currency, INR first, never added together. */
public record WorkloadResponse(List<StageCount> byStatus, List<CurrencyTotals> totals) {

	public record StageCount(ClaimStatus status, long count) {
	}

	public record CurrencyTotals(String currency, long claims, MoneyResponse outstanding, MoneyResponse potential) {
	}
}
```

In `CaseloadQuery.java`, add the imports `java.math.BigDecimal` and `java.util.EnumMap`, then add:

```java
	/** Claim count per stage; stages with no claims are missing. assigneeId null means everyone. */
	Map<ClaimStatus, Long> statusCounts(Long assigneeId) {
		MapSqlParameterSource params = new MapSqlParameterSource("assignee", assigneeId);
		String where = assigneeId == null ? "" : " where c.assigned_adjuster_id = :assignee";
		Map<ClaimStatus, Long> counts = new EnumMap<>(ClaimStatus.class);
		jdbc.query("select c.status, count(*) as claims from claim c" + where + " group by c.status", params, rs -> {
			counts.put(ClaimStatus.valueOf(rs.getString("status")), rs.getLong("claims"));
		});
		return counts;
	}

	record CurrencyTotalRow(String currency, long claims, BigDecimal outstanding, BigDecimal potential) {
	}

	/** Exposure totals per currency, INR first, then alphabetical. Never adds currencies together. */
	List<CurrencyTotalRow> currencyTotals(Long assigneeId) {
		MapSqlParameterSource params = new MapSqlParameterSource("assignee", assigneeId);
		String where = assigneeId == null ? "" : " where c.assigned_adjuster_id = :assignee";
		String sql = """
				select c.currency, count(*) as claims, sum(%s) as outstanding, sum(%s) as potential
				from claim c join policy p on p.id = c.policy_id
				""".formatted(OUTSTANDING, POTENTIAL)
				+ where
				+ " group by c.currency order by case when c.currency = 'INR' then 0 else 1 end, c.currency";
		return jdbc.query(sql, params, (rs, rowNum) -> new CurrencyTotalRow(rs.getString("currency").trim(),
				rs.getLong("claims"), rs.getBigDecimal("outstanding"), rs.getBigDecimal("potential")));
	}
```

In `CaseloadService.java`, add `import java.util.Arrays;` and `import java.util.Map;`, then add:

```java
	public WorkloadResponse workload(CurrentAdjuster adjuster, String assignedTo) {
		Long assigneeId = assignee(adjuster, assignedTo);
		Map<ClaimStatus, Long> counts = query.statusCounts(assigneeId);
		List<WorkloadResponse.StageCount> byStatus = Arrays.stream(ClaimStatus.values())
				.map(status -> new WorkloadResponse.StageCount(status, counts.getOrDefault(status, 0L)))
				.toList();
		List<WorkloadResponse.CurrencyTotals> totals = query.currencyTotals(assigneeId).stream()
				.map(row -> new WorkloadResponse.CurrencyTotals(row.currency(), row.claims(),
						MoneyResponse.of(money(row.outstanding(), row.currency())),
						MoneyResponse.of(money(row.potential(), row.currency()))))
				.toList();
		return new WorkloadResponse(byStatus, totals);
	}
```

In `ClaimController.java`, add below `listClaims`:

```java
	/** A literal path, so Spring prefers it over /{claimId}. Ignores the list's filters (Mine or All only). */
	@GetMapping("/workload")
	WorkloadResponse getWorkload(CurrentAdjuster adjuster, @RequestParam(defaultValue = "me") String assignedTo) {
		return caseload.workload(adjuster, assignedTo);
	}
```

- [ ] **Step 3: Run the tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest='WorkloadApiTest,SampleDataTest,CaseloadApiTest'`

Expected: `Tests run: 21, Failures: 0, Errors: 0` (workload 2, sample data 6, caseload 13).

- [ ] **Step 4: Contract, design, full suite**

```bash
cd backend && ./mvnw -q test -Dtest=OpenApiContractTest -Dcontract.update=true
cd ../frontend && npm run gen:api && npm run build
cd ../backend && ./mvnw verify
```

Expected: backend `Tests run: 113, Failures: 0, Errors: 0`, and the frontend builds.

In `docs/design.md`:
- **Section 3:** after the bullet that starts `- **Table ownership:**`, add:

  ```markdown
  - **One exception, for read-only lists:** the caseload and workload queries (`CaseloadQuery`) join `claim`, `policy`, `adjuster` and `repair_estimate` directly, because sorting and totalling by exposure across all claims needs a single query. They never write. Their outstanding and potential expressions mirror `Exposure`; a test compares both on every sample claim.
  ```

- **Section 5, the `GET /claims?…` row:** replace "id, number, claimant name, type, status, incident date, age in days, outstanding, potential, currency, warning count" with "id, number, claimant name, type, status, incident date, age in days, assigned adjuster, outstanding and potential (each with its currency), warning count (Warnings only)".

- [ ] **Step 5: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add backend contract frontend/src/api/schema.ts docs/design.md JOURNAL.md
git commit -m "Add workload totals per currency and check SQL exposure against the claim page"
```

---

### Task 3: Caseload page

**Files:**
- Create: `frontend/src/features/caseload/api.ts`
- Create: `frontend/src/features/caseload/ClaimsTable.tsx`
- Create: `frontend/src/features/caseload/CaseloadPage.tsx`
- Create: `frontend/src/features/caseload/Caseload.test.tsx`
- Delete: `frontend/src/features/caseload/CaseloadPlaceholder.tsx`
- Modify: `frontend/src/App.tsx` (`/` redirects to `/claims`; `/claims` shows the caseload)
- Modify: `frontend/src/features/claim/ClaimPage.tsx` ("Back to the caseload" goes to `/claims`)
- Modify: `frontend/src/features/claim/api.ts` (stage moves and assessments refresh the caseload and workload)

**Interfaces:**
- **Consumes:** `GET /api/v1/claims` (Task 1), and the regenerated `schema.ts` (Task 2).
- **Produces:**
  - The `/claims` page.
  - `readView` and `writeView` for URL ⇄ view state.
  - `useCaseload(view)` and `useWorkload(assignedTo)`.
  - Query keys `['caseload', adjusterId, view]` and `['workload', adjusterId, assignedTo]`.

- [ ] **Step 1: Write the failing tests**

Create `frontend/src/features/caseload/Caseload.test.tsx`:

```tsx
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { Route, Routes } from 'react-router'
import { beforeEach, describe, expect, it } from 'vitest'
import { setStoredAdjusterId } from '../../shared/adjuster'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import type { ClaimSummary } from './api'
import { CaseloadPage } from './CaseloadPage'

const inr = (amount: string) => ({ amount, currency: 'INR' })

const demoRow: ClaimSummary = {
  id: 12,
  number: 'MC-2026-0012',
  claimantName: 'Rohan Iyer',
  type: 'MOTOR',
  status: 'UNDER_REVIEW',
  incidentDate: '2026-12-02',
  ageDays: 14,
  assignedAdjuster: { id: 1, name: 'Ananya Rao' },
  outstanding: inr('70000.00'),
  potential: inr('495000.00'),
  warningCount: 1,
}

const workload = {
  byStatus: [{ status: 'UNDER_REVIEW', count: 1 }],
  totals: [{ currency: 'INR', claims: 1, outstanding: inr('70000.00'), potential: inr('495000.00') }],
}

/** Serves the caseload and records the query string of every list request. */
function serve(items: ClaimSummary[] = [demoRow]) {
  const requests: URLSearchParams[] = []
  server.use(
    http.get('/api/v1/claims', ({ request }) => {
      requests.push(new URL(request.url).searchParams)
      return HttpResponse.json({ items, page: 0, size: 20, totalItems: items.length, totalPages: 1 })
    }),
    http.get('/api/v1/claims/workload', () => HttpResponse.json(workload)),
  )
  return requests
}

function renderCaseload(route = '/claims') {
  renderWithProviders(
    <Routes>
      <Route path="/claims" element={<CaseloadPage />} />
      <Route path="/claims/:claimId" element={<p>Claim page opened</p>} />
    </Routes>,
    { route },
  )
}

describe('CaseloadPage', () => {
  beforeEach(() => setStoredAdjusterId(1))

  it('lists my active claims, longest-waiting first, by default', async () => {
    const requests = serve()
    renderCaseload()

    const row = (await screen.findByText('MC-2026-0012')).closest('tr')!
    expect(within(row).getByText('Rohan Iyer')).toBeInTheDocument()
    expect(within(row).getByText('14 d')).toBeInTheDocument()
    expect(within(row).getByText('₹70,000')).toBeInTheDocument()
    expect(within(row).getByText('₹4,95,000')).toBeInTheDocument()
    expect(within(row).getByLabelText('1 warning')).toBeInTheDocument()
    expect(screen.queryByRole('columnheader', { name: 'Adjuster' })).not.toBeInTheDocument()
    expect(Object.fromEntries(requests[0])).toMatchObject({
      assignedTo: 'me',
      status: 'OPEN,UNDER_REVIEW,AWAITING_INFO,APPROVED,SETTLED',
      sort: 'age,desc',
      page: '0',
    })
  })

  it('reads filters, sort and page from the URL', async () => {
    const requests = serve()
    renderCaseload('/claims?assignedTo=all&status=CLOSED&type=PROPERTY&q=iyer&sort=outstanding,asc&page=2')

    expect(await screen.findByRole('columnheader', { name: 'Adjuster' })).toBeInTheDocument()
    expect(Object.fromEntries(requests[0])).toMatchObject({
      assignedTo: 'all',
      status: 'CLOSED',
      type: 'PROPERTY',
      q: 'iyer',
      sort: 'outstanding,asc',
      page: '1',
    })
  })

  it('sorts by a column when its header is clicked, then flips the direction', async () => {
    const user = userEvent.setup()
    const requests = serve()
    renderCaseload()
    await screen.findByText('MC-2026-0012')

    await user.click(screen.getByRole('button', { name: /Outstanding/ }))
    await waitFor(() => expect(requests.at(-1)?.get('sort')).toBe('outstanding,desc'))
    await user.click(screen.getByRole('button', { name: /Outstanding/ }))
    await waitFor(() => expect(requests.at(-1)?.get('sort')).toBe('outstanding,asc'))
  })

  it('offers to clear the filters when nothing matches', async () => {
    const user = userEvent.setup()
    const requests = serve([])
    renderCaseload('/claims?q=nobody')

    await user.click(await screen.findByRole('button', { name: 'Clear filters' }))

    await waitFor(() => expect(requests.at(-1)?.has('q')).toBe(false))
  })

  it('opens a claim from its row', async () => {
    const user = userEvent.setup()
    serve()
    renderCaseload()

    await user.click(await screen.findByText('MC-2026-0012'))

    expect(await screen.findByText('Claim page opened')).toBeInTheDocument()
  })
})
```

Run: `cd frontend && npm test`

Expected: FAIL. `./CaseloadPage` and `./api` can't be resolved.

- [ ] **Step 2: View state ⇄ URL, and the queries**

Create `frontend/src/features/caseload/api.ts`:

```ts
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { getJson } from '../../api/client'
import type { components } from '../../api/schema'
import { useCurrentAdjuster } from '../../shared/adjuster'
import type { ClaimStatus, ClaimType } from '../../shared/labels'

export type ClaimSummary = components['schemas']['ClaimSummaryResponse']
export type CaseloadPageData = components['schemas']['CaseloadPageResponse']
export type Workload = components['schemas']['WorkloadResponse']

/** Stages shown by default: Closed and Declined are hidden until chosen. */
export const ACTIVE_STATUSES: ClaimStatus[] = ['OPEN', 'UNDER_REVIEW', 'AWAITING_INFO', 'APPROVED', 'SETTLED']
const DEFAULT_SORT = 'age,desc'

/** Everything the caseload shows, read from and written to the URL (design.md section 3). `page` counts from 1. */
export interface CaseloadView {
  assignedTo: 'me' | 'all'
  statuses: ClaimStatus[]
  type: ClaimType | null
  q: string
  sort: string
  page: number
}

export function readView(params: URLSearchParams): CaseloadView {
  const status = params.get('status')
  return {
    assignedTo: params.get('assignedTo') === 'all' ? 'all' : 'me',
    statuses: status === null ? ACTIVE_STATUSES : (status.split(',').filter(Boolean) as ClaimStatus[]),
    type: (params.get('type') as ClaimType | null) ?? null,
    q: params.get('q') ?? '',
    sort: params.get('sort') ?? DEFAULT_SORT,
    page: Math.max(1, Number(params.get('page') ?? 1) || 1),
  }
}

/** Only values that differ from the defaults go into the URL, so the default view is plain /claims. */
export function writeView(view: CaseloadView): URLSearchParams {
  const params = new URLSearchParams()
  if (view.assignedTo !== 'me') params.set('assignedTo', view.assignedTo)
  const defaultStatuses =
    view.statuses.length === ACTIVE_STATUSES.length && ACTIVE_STATUSES.every((s) => view.statuses.includes(s))
  if (!defaultStatuses) params.set('status', view.statuses.join(','))
  if (view.type) params.set('type', view.type)
  if (view.q) params.set('q', view.q)
  if (view.sort !== DEFAULT_SORT) params.set('sort', view.sort)
  if (view.page !== 1) params.set('page', String(view.page))
  return params
}

/** The API's query string. The API counts pages from 0; an empty stage list means every stage. */
function apiQuery(view: CaseloadView): string {
  const params = new URLSearchParams({
    assignedTo: view.assignedTo,
    sort: view.sort,
    page: String(view.page - 1),
    size: '20',
  })
  if (view.statuses.length > 0) params.set('status', view.statuses.join(','))
  if (view.type) params.set('type', view.type)
  if (view.q) params.set('q', view.q)
  return params.toString()
}

/** The adjuster is part of the key: "my claims" changes when someone else is chosen in the picker. */
export function useCaseload(view: CaseloadView) {
  const [adjusterId] = useCurrentAdjuster()
  return useQuery({
    queryKey: ['caseload', adjusterId, view],
    queryFn: ({ signal }) => getJson<CaseloadPageData>(`/api/v1/claims?${apiQuery(view)}`, signal),
    placeholderData: keepPreviousData,
    enabled: adjusterId !== null,
  })
}

export function useWorkload(assignedTo: 'me' | 'all') {
  const [adjusterId] = useCurrentAdjuster()
  return useQuery({
    queryKey: ['workload', adjusterId, assignedTo],
    queryFn: ({ signal }) => getJson<Workload>(`/api/v1/claims/workload?assignedTo=${assignedTo}`, signal),
    enabled: adjusterId !== null,
  })
}
```

- [ ] **Step 3: The table**

Create `frontend/src/features/caseload/ClaimsTable.tsx`:

```tsx
import { Anchor, Badge, Table, Text, UnstyledButton } from '@mantine/core'
import { Link, useNavigate } from 'react-router'
import { formatDate, formatMoney } from '../../shared/format'
import { claimStatusLabel, claimTypeLabel } from '../../shared/labels'
import type { ClaimSummary } from './api'

const SORTABLE = [
  { field: 'incidentDate', label: 'Incident' },
  { field: 'age', label: 'Age' },
  { field: 'outstanding', label: 'Outstanding' },
  { field: 'potential', label: 'Potential' },
] as const

interface ClaimsTableProps {
  claims: ClaimSummary[]
  sort: string
  onSort: (sort: string) => void
  /** In the All view, rows belong to different adjusters. */
  showAdjuster: boolean
}

/** Caseload rows. A row opens its claim; a sortable header sorts descending, then flips when clicked again. */
export function ClaimsTable({ claims, sort, onSort, showAdjuster }: ClaimsTableProps) {
  const navigate = useNavigate()
  const [sortField, direction] = sort.split(',')

  return (
    <Table highlightOnHover>
      <Table.Thead>
        <Table.Tr>
          <Table.Th>Claim</Table.Th>
          <Table.Th>Claimant</Table.Th>
          <Table.Th>Type</Table.Th>
          <Table.Th>Stage</Table.Th>
          {showAdjuster && <Table.Th>Adjuster</Table.Th>}
          {SORTABLE.map(({ field, label }) => {
            const active = sortField === field
            const next = active && direction === 'desc' ? `${field},asc` : `${field},desc`
            return (
              <Table.Th key={field} aria-sort={active ? (direction === 'asc' ? 'ascending' : 'descending') : undefined}>
                <UnstyledButton onClick={() => onSort(next)} fw={600} fz="sm">
                  {label} {active ? (direction === 'asc' ? '▲' : '▼') : ''}
                </UnstyledButton>
              </Table.Th>
            )
          })}
          <Table.Th>Warnings</Table.Th>
        </Table.Tr>
      </Table.Thead>
      <Table.Tbody>
        {claims.map((claim) => (
          <Table.Tr key={claim.id} style={{ cursor: 'pointer' }} onClick={() => navigate(`/claims/${claim.id}`)}>
            <Table.Td>
              <Anchor component={Link} to={`/claims/${claim.id}`} onClick={(event) => event.stopPropagation()}>
                {claim.number}
              </Anchor>
            </Table.Td>
            <Table.Td>{claim.claimantName}</Table.Td>
            <Table.Td>{claimTypeLabel[claim.type]}</Table.Td>
            <Table.Td>
              <Badge variant="light">{claimStatusLabel[claim.status]}</Badge>
            </Table.Td>
            {showAdjuster && <Table.Td>{claim.assignedAdjuster.name}</Table.Td>}
            <Table.Td>{formatDate(claim.incidentDate)}</Table.Td>
            <Table.Td>{claim.ageDays} d</Table.Td>
            <Table.Td>{formatMoney(claim.outstanding)}</Table.Td>
            <Table.Td>{formatMoney(claim.potential)}</Table.Td>
            <Table.Td>
              {claim.warningCount > 0 ? (
                <Badge
                  color="orange"
                  variant="light"
                  aria-label={`${claim.warningCount} warning${claim.warningCount === 1 ? '' : 's'}`}
                >
                  {claim.warningCount}
                </Badge>
              ) : (
                <Text size="sm" c="dimmed">
                  –
                </Text>
              )}
            </Table.Td>
          </Table.Tr>
        ))}
      </Table.Tbody>
    </Table>
  )
}
```

- [ ] **Step 4: The page**

Create `frontend/src/features/caseload/CaseloadPage.tsx`:

```tsx
import {
  Alert,
  Button,
  Center,
  Group,
  Loader,
  MultiSelect,
  Pagination,
  SegmentedControl,
  Select,
  Stack,
  Text,
  TextInput,
  Title,
} from '@mantine/core'
import { useDebouncedValue, useInterval } from '@mantine/hooks'
import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router'
import { claimStatusLabel, claimTypeLabel, type ClaimStatus, type ClaimType } from '../../shared/labels'
import { readView, useCaseload, writeView, type CaseloadView } from './api'
import { ClaimsTable } from './ClaimsTable'

/** The adjuster's caseload (design.md section 3). Filters, sort and page live in the URL. */
export function CaseloadPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const view = readView(searchParams)
  const caseload = useCaseload(view)
  const setView = (next: CaseloadView) => setSearchParams(writeView(next))

  // The search box updates the URL 300 ms after typing stops. Only the debounced text triggers this.
  const [search, setSearch] = useState(view.q)
  const [debouncedSearch] = useDebouncedValue(search, 300)
  useEffect(() => {
    if (debouncedSearch !== view.q) setView({ ...view, q: debouncedSearch, page: 1 })
  }, [debouncedSearch])

  // Re-render every 10 s so "Updated N s ago" stays true.
  const [now, setNow] = useState(Date.now())
  useInterval(() => setNow(Date.now()), 10_000, { autoInvoke: true })
  const secondsAgo = caseload.dataUpdatedAt ? Math.max(0, Math.round((now - caseload.dataUpdatedAt) / 1000)) : null

  return (
    <Stack>
      <Group justify="space-between">
        <Title order={2}>Caseload</Title>
        <Group gap="xs">
          {secondsAgo !== null && (
            <Text size="xs" c="dimmed">
              Updated {secondsAgo} s ago
            </Text>
          )}
          <Button size="xs" variant="subtle" onClick={() => void caseload.refetch()}>
            Refresh
          </Button>
        </Group>
      </Group>

      <Group align="flex-end">
        <SegmentedControl
          value={view.assignedTo}
          onChange={(value) => setView({ ...view, assignedTo: value as 'me' | 'all', page: 1 })}
          data={[
            { value: 'me', label: 'Mine' },
            { value: 'all', label: 'All' },
          ]}
        />
        <MultiSelect
          label="Stage"
          placeholder="Every stage"
          data={Object.entries(claimStatusLabel).map(([value, label]) => ({ value, label }))}
          value={view.statuses}
          onChange={(values) => setView({ ...view, statuses: values as ClaimStatus[], page: 1 })}
          clearable
          w={320}
        />
        <Select
          label="Type"
          placeholder="Any type"
          data={Object.entries(claimTypeLabel).map(([value, label]) => ({ value, label }))}
          value={view.type}
          onChange={(value) => setView({ ...view, type: value as ClaimType | null, page: 1 })}
          clearable
          w={140}
        />
        <TextInput
          label="Search"
          placeholder="Claim number or claimant"
          value={search}
          onChange={(event) => setSearch(event.currentTarget.value)}
          w={240}
        />
      </Group>

      {caseload.isPending && (
        <Center py="xl">
          <Loader aria-label="Loading caseload" />
        </Center>
      )}
      {caseload.isError && (
        <Alert color="red" title="Couldn't load the caseload">
          <Button size="xs" onClick={() => void caseload.refetch()}>
            Retry
          </Button>
        </Alert>
      )}
      {caseload.isSuccess && caseload.data.items.length === 0 && (
        <Alert color="gray" title="No claims match these filters">
          <Button
            size="xs"
            variant="light"
            onClick={() => {
              setSearch('')
              setSearchParams(new URLSearchParams())
            }}
          >
            Clear filters
          </Button>
        </Alert>
      )}
      {caseload.isSuccess && caseload.data.items.length > 0 && (
        <>
          <ClaimsTable
            claims={caseload.data.items}
            sort={view.sort}
            onSort={(sort) => setView({ ...view, sort, page: 1 })}
            showAdjuster={view.assignedTo === 'all'}
          />
          {caseload.data.totalPages > 1 && (
            <Pagination total={caseload.data.totalPages} value={view.page} onChange={(page) => setView({ ...view, page })} />
          )}
        </>
      )}
    </Stack>
  )
}
```

- [ ] **Step 5: Routes, the back link, and refreshing after changes**

Delete `frontend/src/features/caseload/CaseloadPlaceholder.tsx`.

In `App.tsx`:
- Replace the `CaseloadPlaceholder` import with `import { CaseloadPage } from './features/caseload/CaseloadPage'`.
- Change the `react-router` import to `import { Link, Navigate, Route, Routes } from 'react-router'`.
- Change the title link to `to="/claims"`.
- Make the routes:

```tsx
        <Routes>
          <Route path="/" element={<Navigate to="/claims" replace />} />
          <Route path="/claims" element={<CaseloadPage />} />
          <Route path="/claims/:claimId" element={<ClaimPage />} />
        </Routes>
```

In `ClaimPage.tsx`, change the "Back to the caseload" link to `to="/claims"`. The browser's Back button still returns to a filtered list, because the filters are in the URL.

In `features/claim/api.ts`, inside both `useMoveClaim`'s and `useRecordAssessment`'s `onSuccess`, add:

```ts
      void queryClient.invalidateQueries({ queryKey: ['caseload'] })
      void queryClient.invalidateQueries({ queryKey: ['workload'] })
```

- [ ] **Step 6: Run tests, build and lint**

Run: `cd frontend && npm test && npm run build && ./node_modules/.bin/oxlint`

Expected: `Tests  41 passed (41)`, `✓ built in …`, lint exit code 0.

- [ ] **Step 7: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add -A frontend JOURNAL.md
git commit -m "Add caseload page with filters, sorting and paging kept in the URL"
```

---

### Task 4: Workload strip

**Files:**
- Create: `frontend/src/features/caseload/WorkloadStrip.tsx`
- Modify: `frontend/src/features/caseload/CaseloadPage.tsx` (show the strip)
- Modify: `frontend/src/features/caseload/Caseload.test.tsx` (new test)

**Interfaces:**
- **Consumes:** `GET /api/v1/claims/workload` (Task 2), and `useWorkload` (Task 3).

- [ ] **Step 1: Write the failing test**

In `Caseload.test.tsx`, replace the `workload` fixture with:

```ts
const workload = {
  byStatus: [
    { status: 'OPEN', count: 4 },
    { status: 'UNDER_REVIEW', count: 6 },
    { status: 'AWAITING_INFO', count: 3 },
    { status: 'APPROVED', count: 2 },
    { status: 'DECLINED', count: 0 },
    { status: 'SETTLED', count: 0 },
    { status: 'CLOSED', count: 1 },
  ],
  totals: [
    { currency: 'INR', claims: 14, outstanding: inr('1240000.00'), potential: inr('5800000.00') },
    {
      currency: 'SGD',
      claims: 2,
      outstanding: { amount: '4200.00', currency: 'SGD' },
      potential: { amount: '18000.00', currency: 'SGD' },
    },
  ],
}
```

and add:

```tsx
  it('shows the workload: claims per stage and totals for each currency', async () => {
    serve()
    renderCaseload()

    expect(await screen.findByText('Under review 6')).toBeInTheDocument()
    expect(screen.queryByText(/^Declined/)).not.toBeInTheDocument()
    expect(screen.getByText('Outstanding ₹12,40,000 · Potential ₹58,00,000 · 14 claims')).toBeInTheDocument()
    expect(screen.getByText(/^Outstanding SGD\s4,200 · Potential SGD\s18,000 · 2 claims$/)).toBeInTheDocument()
  })
```

Run: `cd frontend && npm test`

Expected: FAIL. "Under review 6" isn't found.

- [ ] **Step 2: The strip**

Create `frontend/src/features/caseload/WorkloadStrip.tsx`:

```tsx
import { Badge, Card, Group, Stack, Text } from '@mantine/core'
import { formatMoney } from '../../shared/format'
import { claimStatusLabel } from '../../shared/labels'
import { useWorkload } from './api'

/** Claims per stage, and exposure per currency, never added across currencies (ADR 0004). Ignores the filters. */
export function WorkloadStrip({ assignedTo }: { assignedTo: 'me' | 'all' }) {
  const workload = useWorkload(assignedTo)
  if (!workload.isSuccess) return null

  return (
    <Card withBorder padding="sm">
      <Stack gap={6}>
        <Group gap="xs">
          {workload.data.byStatus
            .filter((stage) => stage.count > 0)
            .map((stage) => (
              <Badge key={stage.status} variant="light" color="gray">
                {claimStatusLabel[stage.status]} {stage.count}
              </Badge>
            ))}
        </Group>
        {workload.data.totals.map((total) => (
          <Text key={total.currency} size="sm">
            {`Outstanding ${formatMoney(total.outstanding)} · Potential ${formatMoney(total.potential)} · ${total.claims} ${total.claims === 1 ? 'claim' : 'claims'}`}
          </Text>
        ))}
      </Stack>
    </Card>
  )
}
```

In `CaseloadPage.tsx`, add `import { WorkloadStrip } from './WorkloadStrip'` and put `<WorkloadStrip assignedTo={view.assignedTo} />` directly under the title `Group`.

- [ ] **Step 3: Run tests, build and lint**

Run: `cd frontend && npm test && npm run build && ./node_modules/.bin/oxlint`

Expected: `Tests  42 passed (42)`, `✓ built in …`, lint exit code 0.

- [ ] **Step 4: Check it in the browser**

```bash
docker compose down -v && docker compose up -d --wait     # fresh sample data
(cd backend && ./mvnw spring-boot:run)    # terminal 1
(cd frontend && npm run dev)              # terminal 2
```

Open http://localhost:5173. It redirects to `/claims`. As **Ananya Rao**, expect:
- **The list:** her active claims, longest-waiting first, including **MC-2026-0012** with ₹70,000 outstanding and an orange warning count. The workload strip shows her stage counts, and INR totals on their own line.
- **All:** choose **All**. The list gains an Adjuster column, the strip widens, and **SGD** and **AED** totals appear on separate lines, never added to INR.
- **Search:** type `iyer` and the list narrows to Rohan Iyer. Copy the URL into a new tab and the same view opens.
- **Sorting:** click **Outstanding** twice, and the direction flips.
- **Open a claim:** click MC-2026-0012 and the claim page opens. The browser's **Back** button returns to the filtered list.
- **Switch adjuster:** choose **Vikram Mehta** in the picker, and "Mine" switches to his claims.

Stop both processes.

- [ ] **Step 5: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add frontend JOURNAL.md
git commit -m "Add workload strip with per-currency totals"
```
