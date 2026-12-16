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
