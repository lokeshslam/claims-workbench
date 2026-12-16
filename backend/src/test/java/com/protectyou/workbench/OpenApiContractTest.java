package com.protectyou.workbench;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The API must match the committed contract (ADR 0013). A change to the API fails this test until
 * contract/openapi.json is regenerated, so every contract change shows up in review as a file diff.
 */
@IntegrationTest
class OpenApiContractTest {

	private static final Path CONTRACT = Path.of("..", "contract", "openapi.json");

	private static final String HOW_TO_UPDATE = "If the change is intended, run "
			+ "'cd backend && ./mvnw test -Dtest=OpenApiContractTest -Dcontract.update=true', "
			+ "then 'cd frontend && npm run gen:api', and commit both files.";

	@Autowired
	MockMvc mockMvc;

	@Test
	void matchesTheCommittedContract() throws Exception {
		String live = mockMvc.perform(get("/v3/api-docs"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8) + "\n";

		if (Boolean.getBoolean("contract.update")) {
			Files.createDirectories(CONTRACT.getParent());
			Files.writeString(CONTRACT, live);
		}

		assertThat(CONTRACT).as("contract/openapi.json is missing. " + HOW_TO_UPDATE).exists();
		assertThat(live).as("The API no longer matches contract/openapi.json. " + HOW_TO_UPDATE)
				.isEqualTo(Files.readString(CONTRACT));
	}
}
