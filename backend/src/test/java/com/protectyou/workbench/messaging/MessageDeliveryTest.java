package com.protectyou.workbench.messaging;

import java.time.Duration;
import java.time.Instant;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.protectyou.workbench.IntegrationTest;
import com.protectyou.workbench.TestData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Drives the sender directly with a chosen "now"; the 2-second schedule is off in tests (IntegrationTest). */
@IntegrationTest
class MessageDeliveryTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	@Autowired
	MessageDelivery delivery;

	@Autowired
	TestRepairerGateway gateway;

	long ananya;
	long repairer;
	long claimId;

	@BeforeEach
	void setUp() {
		gateway.reset();
		ananya = data.adjuster("Ananya Test");
		repairer = data.repairer("Sharma Test Works");
		claimId = data.insert(data.claimFor(ananya).repairer(repairer));
	}

	@Test
	void deliversADueMessage() throws Exception {
		send("Please share photos.", "draft-1");

		assertThat(delivery.deliverDue(Instant.now())).isEqualTo(1);

		thread().andExpect(jsonPath("$[0].status").value("DELIVERED"))
				.andExpect(jsonPath("$[0].attempts").value(1))
				.andExpect(jsonPath("$[0].deliveredAt").isNotEmpty());
		assertThat(gateway.sent()).extracting(RepairerDelivery::body).containsExactly("Please share photos.");
	}

	@Test
	void triesAgainTwoSecondsAfterAFailure() throws Exception {
		gateway.failFor(repairer);
		send("Please share photos.", "draft-1");
		Instant now = Instant.now();

		delivery.deliverDue(now);

		thread().andExpect(jsonPath("$[0].status").value("SENDING"))
				.andExpect(jsonPath("$[0].attempts").value(1))
				.andExpect(jsonPath("$[0].lastError").value("Repairer system unavailable"));
		assertThat(delivery.deliverDue(now.plusMillis(1999))).isZero();
		assertThat(delivery.deliverDue(now.plusSeconds(2))).isEqualTo(1);
	}

	@Test
	void givesUpAfterFiveAttempts() throws Exception {
		gateway.failFor(repairer);
		send("Please share photos.", "draft-1");

		Instant last = failFiveTimes();

		thread().andExpect(jsonPath("$[0].status").value("FAILED"))
				.andExpect(jsonPath("$[0].attempts").value(5))
				.andExpect(jsonPath("$[0].lastError").value("Repairer system unavailable"));
		assertThat(delivery.deliverDue(last.plus(Duration.ofHours(1)))).isZero();
	}

	@Test
	void treatsASlowRepairerAsAFailedAttempt() throws Exception {
		gateway.answerAfter(Duration.ofMillis(500)); // tests time out after 200 ms (IntegrationTest)
		send("Please share photos.", "draft-1");

		delivery.deliverDue(Instant.now());

		thread().andExpect(jsonPath("$[0].status").value("SENDING"))
				.andExpect(jsonPath("$[0].attempts").value(1))
				.andExpect(jsonPath("$[0].lastError").value("No answer from the repairer's system within 200 ms"));
	}

	@Test
	void attemptsAtMostTenMessagesPerRun() throws Exception {
		for (int i = 0; i < 11; i++) {
			send("Message " + i, "draft-" + i);
		}
		Instant now = Instant.now();

		assertThat(delivery.deliverDue(now)).isEqualTo(10);
		assertThat(delivery.deliverDue(now)).isEqualTo(1);
	}

	@Test
	void retrySendsAFailedMessageAgain() throws Exception {
		gateway.failFor(repairer);
		long id = send("Please share photos.", "draft-1");
		failFiveTimes();
		gateway.reset();

		mockMvc.perform(post("/api/v1/messages/{id}/retry", id).header("X-Adjuster-Id", ananya))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.status").value("SENDING"))
				.andExpect(jsonPath("$.attempts").value(0))
				.andExpect(jsonPath("$.lastError").value(nullValue()));
		assertThat(delivery.deliverDue(Instant.now())).isEqualTo(1);
		thread().andExpect(jsonPath("$[0].status").value("DELIVERED"));
	}

	@Test
	void retriesOnlyFailedMessages() throws Exception {
		long id = send("Please share photos.", "draft-1");

		mockMvc.perform(post("/api/v1/messages/{id}/retry", id).header("X-Adjuster-Id", ananya))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("MESSAGE_NOT_FAILED"));
	}

	/** Runs the sender at each retry time until the fifth attempt has failed. Returns the last "now". */
	private Instant failFiveTimes() {
		Instant now = Instant.now();
		for (int wait : new int[] { 0, 2, 4, 8, 16 }) {
			now = now.plusSeconds(wait);
			assertThat(delivery.deliverDue(now)).isEqualTo(1);
		}
		return now;
	}

	private long send(String body, String key) throws Exception {
		String response = mockMvc.perform(post("/api/v1/claims/{id}/messages", claimId)
				.header("X-Adjuster-Id", ananya)
				.header("Idempotency-Key", key)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"body\": \"" + body + "\"}"))
				.andExpect(status().isAccepted())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(response, "$.id")).longValue();
	}

	private ResultActions thread() throws Exception {
		return mockMvc.perform(get("/api/v1/claims/{id}/messages", claimId).header("X-Adjuster-Id", ananya));
	}
}
