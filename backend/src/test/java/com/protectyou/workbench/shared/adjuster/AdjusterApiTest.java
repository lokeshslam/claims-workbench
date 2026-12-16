package com.protectyou.workbench.shared.adjuster;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.protectyou.workbench.IntegrationTest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class AdjusterApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void listsAdjustersSortedByNameWithoutNeedingTheHeader() throws Exception {
		jdbc.update("insert into adjuster (name) values ('Zara Test'), ('Aarav Test')");

		mockMvc.perform(get("/api/v1/adjusters"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].name").value("Aarav Test"))
				.andExpect(jsonPath("$[1].name").value("Zara Test"))
				.andExpect(jsonPath("$[0].id").isNumber());
	}

	@Test
	void resolvesTheAdjusterFromTheHeader() throws Exception {
		Long id = insertAdjuster("Ananya Test");

		mockMvc.perform(get("/api/v1/test/whoami").header("X-Adjuster-Id", id))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(id))
				.andExpect(jsonPath("$.name").value("Ananya Test"));
	}

	@Test
	void rejectsAMissingHeader() throws Exception {
		mockMvc.perform(get("/api/v1/test/whoami"))
				.andExpect(status().isUnauthorized())
				.andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code").value("UNKNOWN_ADJUSTER"))
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.detail").value("Missing X-Adjuster-Id header"));
	}

	@Test
	void rejectsAnUnknownAdjuster() throws Exception {
		mockMvc.perform(get("/api/v1/test/whoami").header("X-Adjuster-Id", "999999"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNKNOWN_ADJUSTER"))
				.andExpect(jsonPath("$.detail").value("No adjuster with id 999999"));
	}

	@Test
	void rejectsANonNumericHeader() throws Exception {
		mockMvc.perform(get("/api/v1/test/whoami").header("X-Adjuster-Id", "abc"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNKNOWN_ADJUSTER"))
				.andExpect(jsonPath("$.detail").value("X-Adjuster-Id must be a number"));
	}

	private Long insertAdjuster(String name) {
		return jdbc.queryForObject("insert into adjuster (name) values (?) returning id", Long.class, name);
	}
}
