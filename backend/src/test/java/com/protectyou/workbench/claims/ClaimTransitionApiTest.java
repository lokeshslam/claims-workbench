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
