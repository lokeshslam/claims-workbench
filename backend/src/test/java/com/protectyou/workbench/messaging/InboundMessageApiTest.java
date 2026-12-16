package com.protectyou.workbench.messaging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.protectyou.workbench.IntegrationTest;
import com.protectyou.workbench.TestData;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The repairer's system calling in. It sends no X-Adjuster-Id: it isn't an adjuster. */
@IntegrationTest
class InboundMessageApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	long ananya;
	long repairer;
	long claimId;
	String claimNumber;

	@BeforeEach
	void setUp() {
		ananya = data.adjuster("Ananya Test");
		repairer = data.repairer("Sharma Test Works");
		claimId = data.insert(data.claimFor(ananya).repairer(repairer)); // reserve ₹70,000
		claimNumber = data.claimNumber(claimId);
	}

	@Test
	void storesAReplyFromTheClaimsRepairer() throws Exception {
		reply(repairer, claimNumber, "Photos uploaded.", null)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.direction").value("INBOUND"))
				.andExpect(jsonPath("$.status").value("RECEIVED"))
				.andExpect(jsonPath("$.sentBy").value(nullValue()))
				.andExpect(jsonPath("$.repairer.name").value("Sharma Test Works"));
		thread().andExpect(jsonPath("$[0].body").value("Photos uploaded."));
	}

	@Test
	void savesARevisedEstimateAndRaisesTheReserveWarning() throws Exception {
		reply(repairer, claimNumber, "Rear panel also needs replacing.", "{\"amount\": \"85000\", \"currency\": \"INR\"}")
				.andExpect(status().isCreated());

		mockMvc.perform(get("/api/v1/claims/{id}/estimates", claimId).header("X-Adjuster-Id", ananya))
				.andExpect(jsonPath("$[0].amount.amount").value("85000.00"))
				.andExpect(jsonPath("$[0].description").value("Rear panel also needs replacing."));
		mockMvc.perform(get("/api/v1/claims/{id}", claimId).header("X-Adjuster-Id", ananya))
				.andExpect(jsonPath("$.warnings[*].code").value(hasItem("ESTIMATE_EXCEEDS_RESERVE")));
	}

	@Test
	void refusesARepairerTheClaimIsNotAssignedTo() throws Exception {
		long otherRepairer = data.repairer("Coastal Test Motors");

		reply(otherRepairer, claimNumber, "Hello", null)
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("WRONG_REPAIRER"));
	}

	@Test
	void refusesAnUnknownClaimNumber() throws Exception {
		reply(repairer, "MC-NOPE", "Hello", null)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No claim with number MC-NOPE"));
	}

	@Test
	void refusesAnUnknownRepairer() throws Exception {
		reply(999999, claimNumber, "Hello", null)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No repairer with id 999999"));
	}

	@Test
	void refusesAnEstimateInAnotherCurrencyAndStoresNothing() throws Exception {
		reply(repairer, claimNumber, "Revised estimate.", "{\"amount\": \"85000\", \"currency\": \"SGD\"}")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CURRENCY_MISMATCH"));
		thread().andExpect(jsonPath("$.length()").value(0));
	}

	private ResultActions reply(long fromRepairer, String number, String body, String revisedEstimate) throws Exception {
		String json = "{\"claimNumber\": \"%s\", \"body\": \"%s\", \"revisedEstimate\": %s}"
				.formatted(number, body, revisedEstimate == null ? "null" : revisedEstimate);
		return mockMvc.perform(post("/api/v1/integrations/repairers/{id}/messages", fromRepairer)
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions thread() throws Exception {
		return mockMvc.perform(get("/api/v1/claims/{id}/messages", claimId).header("X-Adjuster-Id", ananya));
	}
}
