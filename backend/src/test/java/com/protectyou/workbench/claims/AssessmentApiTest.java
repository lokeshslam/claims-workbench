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
import static org.hamcrest.Matchers.nullValue;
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
				// The payment suggestion appears once the claim is Approved, not while it is still under review.
				.andExpect(jsonPath("$.money.payable").value(nullValue()))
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
