package com.protectyou.workbench.documents;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.protectyou.workbench.IntegrationTest;
import com.protectyou.workbench.TestData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class DocumentApiTest {

	static final byte[] PDF = "%PDF-1.7\n% test document\n".getBytes(StandardCharsets.US_ASCII);
	static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13 };

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	DocumentStorage storage;

	long ananya;
	long claimId;

	@BeforeEach
	void setUp() {
		ananya = data.adjuster("Ananya Test");
		claimId = data.insert(data.claimFor(ananya));
	}

	@Test
	void uploadsAndListsADocument() throws Exception {
		upload("police-report.pdf", "application/pdf", PDF, "POLICE_REPORT")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.fileName").value("police-report.pdf"))
				.andExpect(jsonPath("$.contentType").value("application/pdf"))
				.andExpect(jsonPath("$.sizeBytes").value(PDF.length))
				.andExpect(jsonPath("$.category").value("POLICE_REPORT"))
				.andExpect(jsonPath("$.uploadedBy.name").value("Ananya Test"));

		list().andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].fileName").value("police-report.pdf"));
	}

	@Test
	void downloadsTheSameBytesWithTheOriginalName() throws Exception {
		long id = idOf(upload("police-report.pdf", "application/pdf", PDF, "POLICE_REPORT"));

		mockMvc.perform(get("/api/v1/documents/{id}/content", id).header("X-Adjuster-Id", ananya))
				.andExpect(status().isOk())
				.andExpect(content().contentType("application/pdf"))
				.andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("police-report.pdf")))
				.andExpect(content().bytes(PDF));
	}

	@Test
	void trustsTheFileContentsNotTheDeclaredType() throws Exception {
		upload("photo.pdf", "application/pdf", PNG, "PHOTO")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.contentType").value("image/png"));
	}

	@Test
	void refusesAnUnsupportedFileType() throws Exception {
		upload("notes.pdf", "application/pdf", "just some text".getBytes(StandardCharsets.UTF_8), "OTHER")
				.andExpect(status().isUnsupportedMediaType())
				.andExpect(jsonPath("$.code").value("UNSUPPORTED_FILE_TYPE"));
		list().andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void refusesAFileOverTenMegabytes() throws Exception {
		byte[] tooLarge = Arrays.copyOf(PDF, 10 * 1024 * 1024 + 1);

		upload("scan.pdf", "application/pdf", tooLarge, "OTHER")
				.andExpect(status().isContentTooLarge())
				.andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
	}

	@Test
	void requiresACategory() throws Exception {
		mockMvc.perform(multipart("/api/v1/claims/{id}/documents", claimId)
				.file(new MockMultipartFile("file", "photo.png", "image/png", PNG))
				.header("X-Adjuster-Id", ananya))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors[0].field").value("category"));
	}

	@Test
	void deletesTheRecordAndTheFile() throws Exception {
		long id = idOf(upload("photo.png", "image/png", PNG, "PHOTO"));
		String path = storagePathOf(id);
		assertThat(storage.exists(path)).isTrue();

		mockMvc.perform(delete("/api/v1/documents/{id}", id).header("X-Adjuster-Id", ananya))
				.andExpect(status().isNoContent());

		list().andExpect(jsonPath("$.length()").value(0));
		assertThat(storage.exists(path)).isFalse();
	}

	@Test
	void keepsUploadsInsideTheClaimsFolder() throws Exception {
		long id = idOf(upload("../../evil.pdf", "application/pdf", PDF, "OTHER")
				.andExpect(jsonPath("$.fileName").value("evil.pdf")));

		assertThat(storagePathOf(id)).startsWith(claimId + "/").doesNotContain("evil");
	}

	@Test
	void refusesAnUnknownDocument() throws Exception {
		mockMvc.perform(get("/api/v1/documents/{id}/content", 999999).header("X-Adjuster-Id", ananya))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No document with id 999999"));
	}

	private ResultActions upload(String fileName, String declaredType, byte[] bytes, String category) throws Exception {
		return mockMvc.perform(multipart("/api/v1/claims/{id}/documents", claimId)
				.file(new MockMultipartFile("file", fileName, declaredType, bytes))
				.param("category", category)
				.header("X-Adjuster-Id", ananya));
	}

	private ResultActions list() throws Exception {
		return mockMvc.perform(get("/api/v1/claims/{id}/documents", claimId).header("X-Adjuster-Id", ananya));
	}

	private static long idOf(ResultActions result) throws Exception {
		return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
	}

	private String storagePathOf(long documentId) {
		return jdbc.queryForObject("select storage_path from document where id = ?", String.class, documentId);
	}
}
