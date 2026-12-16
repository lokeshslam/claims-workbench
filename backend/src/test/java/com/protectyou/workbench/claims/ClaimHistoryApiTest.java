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
				.andExpect(jsonPath("$.code").value("NOT_FOUND"))
				// Our message, not Spring's: proves the claim was looked up, not that the endpoint is missing.
				.andExpect(jsonPath("$.detail").value("No claim with id 999999"));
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
