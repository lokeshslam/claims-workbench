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
				.andExpect(jsonPath("$.money.latestEstimate").value(nullValue()))
				.andExpect(jsonPath("$.money.payable").value(nullValue()));
	}

	@Test
	void suggestsWhatToPayFromTheCurrentAssessment() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).status("APPROVED").reserve("60000.00"));
		data.assessment(claimId, "ACCEPT", 100, "60000.00", adjusterId);

		getClaim(claimId).andExpect(jsonPath("$.money.payable.amount").value("55000.00"));
	}

	@Test
	void suggestsNoPaymentOnceTheClaimIsSettled() throws Exception {
		long claimId = data.insert(data.claimFor(adjusterId).status("SETTLED").reserve("60000.00").paid("55000.00"));
		data.assessment(claimId, "ACCEPT", 100, "60000.00", adjusterId);

		getClaim(claimId)
				.andExpect(jsonPath("$.money.outstanding.amount").value("5000.00"))
				.andExpect(jsonPath("$.money.payable").value(nullValue()));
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
