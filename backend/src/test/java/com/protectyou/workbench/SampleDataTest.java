package com.protectyou.workbench;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Loads the sample data the way a local run does, so a broken seed file fails the build. */
@IntegrationTest
@ActiveProfiles("local")
class SampleDataTest {

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	MockMvc mockMvc;

	@Test
	void showsEveryWarningSomewhereInTheSampleData() throws Exception {
		Set<String> codes = new TreeSet<>();
		for (long claimId = 1; claimId <= 25; claimId++) {
			String json = mockMvc.perform(get("/api/v1/claims/{id}", claimId).header("X-Adjuster-Id", 1))
					.andExpect(status().isOk())
					.andReturn().getResponse().getContentAsString();
			List<String> claimCodes = JsonPath.read(json, "$.warnings[*].code");
			codes.addAll(claimCodes);
		}

		assertThat(codes).containsExactlyInAnyOrder("POLICY_NOT_ACTIVE", "INCIDENT_OUTSIDE_POLICY_PERIOD",
				"LOSS_NOT_COVERED", "ESTIMATE_EXCEEDS_LIMIT", "ESTIMATE_EXCEEDS_RESERVE", "EXCESS_APPLIES");
	}

	@Test
	void loadsTheSampleDataSet() {
		assertThat(count("adjuster")).isEqualTo(3);
		assertThat(count("repairer")).isEqualTo(6);
		assertThat(count("policy")).isEqualTo(25);
		assertThat(count("claim")).isEqualTo(25);
	}

	@Test
	void coversEveryStageMarketAndCurrency() {
		assertThat(distinct("status")).containsExactlyInAnyOrder(
				"OPEN", "UNDER_REVIEW", "AWAITING_INFO", "APPROVED", "DECLINED", "SETTLED", "CLOSED");
		assertThat(distinct("market")).containsExactlyInAnyOrder(
				"IN_NORTH", "IN_SOUTH", "IN_EAST", "IN_WEST", "SG", "AE");
		assertThat(distinct("currency")).containsExactlyInAnyOrder("INR", "SGD", "AED");
	}

	@Test
	void includesTheDemoClaimWithAnEstimateAboveItsReserve() {
		Map<String, Object> demo = jdbc.queryForMap("""
				select c.status, c.reserve_amount, a.name as adjuster,
				       (select e.amount from repair_estimate e where e.claim_id = c.id
				        order by e.received_at desc limit 1) as latest_estimate
				from claim c join adjuster a on a.id = c.assigned_adjuster_id
				where c.number = 'MC-2026-0012'""");

		assertThat(demo.get("status")).isEqualTo("UNDER_REVIEW");
		assertThat(demo.get("adjuster")).isEqualTo("Ananya Rao");
		assertThat((BigDecimal) demo.get("reserve_amount")).isEqualByComparingTo("70000");
		assertThat((BigDecimal) demo.get("latest_estimate")).isEqualByComparingTo("85000");
	}

	@Test
	void continuesIdsAfterTheSampleRows() {
		Long nextClaimId = jdbc.queryForObject("""
				insert into claim (number, type, status, market, currency, policy_id, assigned_adjuster_id,
				  claimant_name, incident_date, incident_location, loss_type, incident_description, reported_at)
				values ('MC-TEST-0001', 'MOTOR', 'OPEN', 'IN_NORTH', 'INR', 1, 1,
				  'Test Claimant', current_date, 'Test', 'OWN_DAMAGE', 'Test', now())
				returning id""", Long.class);

		assertThat(nextClaimId).isGreaterThan(25L);
	}

	/** The caseload works out exposure in SQL and the claim page in Java (Exposure); they must agree. */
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

	private int count(String table) {
		return jdbc.queryForObject("select count(*) from " + table, Integer.class);
	}

	private List<String> distinct(String claimColumn) {
		return jdbc.queryForList("select distinct " + claimColumn + " from claim", String.class)
				.stream().map(String::trim).toList();
	}
}
