package com.protectyou.workbench.messaging;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.protectyou.workbench.IntegrationTest;
import com.protectyou.workbench.TestData;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class MessageApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	long ananya;
	long repairer;
	long claimId;

	@BeforeEach
	void setUp() {
		ananya = data.adjuster("Ananya Test");
		repairer = data.repairer("Sharma Test Works");
		claimId = data.insert(data.claimFor(ananya).repairer(repairer));
	}

	@Test
	void queuesAMessageForDelivery() throws Exception {
		send("Please share photos of the rear panel.", "draft-1")
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.direction").value("OUTBOUND"))
				.andExpect(jsonPath("$.body").value("Please share photos of the rear panel."))
				.andExpect(jsonPath("$.status").value("SENDING"))
				.andExpect(jsonPath("$.attempts").value(0))
				.andExpect(jsonPath("$.sentBy.name").value("Ananya Test"))
				.andExpect(jsonPath("$.repairer.name").value("Sharma Test Works"))
				.andExpect(jsonPath("$.deliveredAt").value(nullValue()));
	}

	@Test
	void listsTheThreadOldestFirst() throws Exception {
		send("First", "draft-1");
		send("Second", "draft-2");

		thread().andExpect(status().isOk()).andExpect(jsonPath("$[*].body").value(contains("First", "Second")));
	}

	@Test
	void returnsTheOriginalMessageWhenASendIsRepeated() throws Exception {
		String first = send("Please share photos.", "draft-1").andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(first, "$.id")).longValue();

		send("Please share photos.", "draft-1")
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.id").value(id));
		thread().andExpect(jsonPath("$.length()").value(1));
	}

	@Test
	void refusesAKeyReusedForADifferentMessage() throws Exception {
		send("Please share photos.", "draft-1");

		send("Something else entirely.", "draft-1")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
	}

	@Test
	void requiresAnIdempotencyKey() throws Exception {
		mockMvc.perform(post("/api/v1/claims/{id}/messages", claimId).header("X-Adjuster-Id", ananya)
				.contentType(MediaType.APPLICATION_JSON).content("{\"body\": \"Hello\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors[0].field").value("Idempotency-Key"));
	}

	@Test
	void refusesAnEmptyMessage() throws Exception {
		send("   ", "draft-1")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("body"));
	}

	@Test
	void refusesAClaimWithNoRepairer() throws Exception {
		claimId = data.insert(data.claimFor(ananya));

		send("Hello", "draft-1")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("NO_REPAIRER"));
	}

	@Test
	void refusesAnUnknownClaim() throws Exception {
		claimId = 999999;

		send("Hello", "draft-1")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No claim with id 999999"));
	}

	private ResultActions send(String body, String key) throws Exception {
		return mockMvc.perform(post("/api/v1/claims/{id}/messages", claimId)
				.header("X-Adjuster-Id", ananya)
				.header("Idempotency-Key", key)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"body\": \"" + body + "\"}"));
	}

	private ResultActions thread() throws Exception {
		return mockMvc.perform(get("/api/v1/claims/{id}/messages", claimId).header("X-Adjuster-Id", ananya));
	}
}
