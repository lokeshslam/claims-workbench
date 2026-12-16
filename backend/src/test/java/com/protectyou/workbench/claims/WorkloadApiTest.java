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
