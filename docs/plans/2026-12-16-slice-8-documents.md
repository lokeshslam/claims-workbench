# Slice 8: Documents — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Attach supporting documents (photos, estimates, police reports) to a claim: upload, list, download and delete. PDF, JPEG and PNG only, up to 10 MB, stored on local disk. This is basic depth by design (ADR 0001).

**Architecture:**
- **New `documents` module:** owns the existing `document` table.
- **Storage:** files go under `workbench.documents.root/{claimId}/{random id}`, so the uploaded file name never becomes part of a path.
- **File types:** recognised from the file's first bytes, not from its name or the type the browser declares.
- **File and row stay in step:** a rolled-back upload deletes its file, and a failed file delete keeps its row.
- **Frontend:** a Documents panel on the claim page. Uploads are sent as multipart; downloads go through `fetch` (so the adjuster header goes with them) and are saved as a blob.

**Tech stack:** as before. **No new dependencies.** Checked before writing this plan:
- **Spring 7.1** has `HttpStatus.CONTENT_TOO_LARGE` (413) and `UNSUPPORTED_MEDIA_TYPE` (415), and its test API has `status().isContentTooLarge()`. `ResponseEntityExceptionHandler.handleMaxUploadSizeExceededException` can be overridden, so Spring's own upload limit can answer with our `FILE_TOO_LARGE` code.
- **Mantine `FileInput`** works with `userEvent.upload` in tests.
- **The upload test needs a workaround.** In the frontend test environment, a `File` sent through `fetch` reaches MSW named "blob" with its contents replaced by the text "undefined". jsdom's `File` isn't the one Node's `fetch` understands, and real browsers aren't affected.
  - So the upload test checks the form the app hands to `fetch`.
  - The backend tests check real bytes, and the real-app check uploads a real file.
  - Both throwaway checks are deleted.
- **Schema:** the `document` table exists in `V1__schema.sql`, with the categories `PHOTO`, `ESTIMATE`, `POLICE_REPORT` and `OTHER`. There's no sample document data.

## Global constraints

- **Endpoints** (design.md section 5):
  - `GET /api/v1/claims/{id}/documents`: the list, newest first.
  - `POST /api/v1/claims/{id}/documents`: multipart with `file` and `category`. PDF, JPEG or PNG, up to 10 MB. Returns 201.
  - `GET /api/v1/documents/{id}/content`: the download.
  - `DELETE /api/v1/documents/{id}`: deletes the record and the file. Returns 204.
- **Errors:** too large gives 413 `FILE_TOO_LARGE`; another file type gives 415 `UNSUPPORTED_FILE_TYPE`; a missing file or category gives 400 `VALIDATION_FAILED`.
- **Claim version:** documents don't change it (design.md section 4).
- **Double uploads:** the upload button is disabled while an upload runs. The server doesn't de-duplicate (a known gap, already in design.md).
- **Way of working:** each task regenerates the contract if it changes the API, and adds its journal entry before asking to commit.

## Decisions made in this plan (confirm or change before Task 1)

1. **The file's type comes from its contents** (the first bytes: `%PDF-`, JPEG's `FF D8 FF`, PNG's signature). The browser's declared type and the file extension are ignored, and the type stored and served back is the one detected. A PNG renamed `.pdf` is stored as a PNG, and a text file renamed `.pdf` is refused.
2. **Storage names are generated:** `{claimId}/{random id}`, under `./data/documents` (git-ignored).
   - **The uploaded name** is kept only for display and for the download's file name, with any folder part removed. `../../evil.pdf` is shown as `evil.pdf` and stored like any other file.
   - **A defensive check:** every stored path must stay inside the root.
3. **The file and the row stay in step:**
   - **Upload:** writes the file, then the row. If the transaction rolls back, the file is deleted, which also cleans up after every test.
   - **Delete:** removes the row, then the file. If the file can't be deleted, the row is kept, so there's never a record pointing at nothing.
4. **The 10 MB limit has one setting,** `spring.servlet.multipart.max-file-size=10MB`, read in two places:
   - **Spring's upload parser** stops oversize real requests early.
   - **The upload code** checks it again, which also covers tests (they bypass the parser).

   Both answer 413 `FILE_TOO_LARGE`.
5. **Downloads go through `fetch` with the `X-Adjuster-Id` header,** saved as a blob, instead of a plain link (a link can't send headers). Every adjuster endpoint keeps needing the header, and the same approach will work later with real sign-in tokens.
6. **Delete asks for confirmation.** Any adjuster can delete any document (access control is already a known gap).
7. **A category is required** when uploading: Photo, Repair estimate, Police report, Other.
8. **Panel position:** the Documents panel goes right after Repair estimates, since photos and reports are evidence reviewed next to the estimate.

**Expected test counts:** backend 138 → 147, frontend 53 → 59. **Estimate:** 35 min (the roadmap had 20; this plan is two tasks with a real-app check).

---

### Task 1: Upload, list, download and delete (backend)

**Files:**
- Modify: `.gitignore` (stored files)
- Modify: `backend/src/main/resources/application.properties` (upload limit, storage root)
- Modify: `backend/src/test/java/com/protectyou/workbench/IntegrationTest.java` (test storage root)
- Create: `backend/src/test/java/com/protectyou/workbench/documents/DocumentApiTest.java`
- Create: `backend/src/main/java/com/protectyou/workbench/documents/DocumentCategory.java`
- Create: `backend/src/main/java/com/protectyou/workbench/documents/FileType.java`
- Create: `backend/src/main/java/com/protectyou/workbench/documents/ClaimDocument.java`
- Create: `backend/src/main/java/com/protectyou/workbench/documents/ClaimDocumentRepository.java`
- Create: `backend/src/main/java/com/protectyou/workbench/documents/DocumentStorage.java`
- Create: `backend/src/main/java/com/protectyou/workbench/documents/FileTooLargeException.java`
- Create: `backend/src/main/java/com/protectyou/workbench/documents/UnsupportedFileTypeException.java`
- Create: `backend/src/main/java/com/protectyou/workbench/documents/DocumentResponse.java`
- Create: `backend/src/main/java/com/protectyou/workbench/documents/DocumentService.java`
- Create: `backend/src/main/java/com/protectyou/workbench/documents/DocumentController.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/shared/error/ApiExceptionHandler.java` (Spring's upload limit gives `FILE_TOO_LARGE`)
- Modify: `contract/openapi.json`, `frontend/src/api/schema.ts` (regenerated)

**Interfaces:**
- **Consumes:** `ClaimDirectory.get` (slice 7).
- **Produces:**
  - The four endpoints, with operationIds `listDocuments`, `uploadDocument`, `downloadDocument` and `deleteDocument`.
  - `DocumentResponse {id, fileName, contentType, sizeBytes, category, uploadedBy, uploadedAt}`.

- [ ] **Step 1: Settings, and the failing tests**

Add to the repository's `.gitignore`:

```gitignore
# Uploaded documents (workbench.documents.root, run from backend/)
/backend/data/
```

Add to `application.properties`:

```properties
# Documents (design.md section 5): PDF, JPEG or PNG up to 10 MB, on local disk. DocumentService reads the same
# max-file-size, so Spring's upload parser and the upload code apply one limit.
spring.servlet.multipart.max-file-size=10MB
spring.servlet.multipart.max-request-size=11MB
workbench.documents.root=./data/documents
```

In `IntegrationTest.java`, add to the `@SpringBootTest` properties:

```java
		// Inside target/, so a clean build removes anything a test leaves behind.
		"workbench.documents.root=target/test-documents"
```

Create `backend/src/test/java/com/protectyou/workbench/documents/DocumentApiTest.java`:

```java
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
```

Run: `cd backend && ./mvnw -q test -Dtest=DocumentApiTest`

Expected: FAIL to compile, because `DocumentStorage` doesn't exist.

- [ ] **Step 2: The document and its storage**

Create `backend/src/main/java/com/protectyou/workbench/documents/DocumentCategory.java`:

```java
package com.protectyou.workbench.documents;

public enum DocumentCategory {
	PHOTO, ESTIMATE, POLICE_REPORT, OTHER
}
```

Create `backend/src/main/java/com/protectyou/workbench/documents/FileType.java`:

```java
package com.protectyou.workbench.documents;

import java.util.Arrays;
import java.util.Optional;

/** The accepted file types, recognised by their first bytes rather than by name or declared type. */
enum FileType {

	PDF("application/pdf", new byte[] { '%', 'P', 'D', 'F', '-' }),
	JPEG("image/jpeg", new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF }),
	PNG("image/png", new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A });

	private final String contentType;
	private final byte[] signature;

	FileType(String contentType, byte[] signature) {
		this.contentType = contentType;
		this.signature = signature;
	}

	String contentType() {
		return contentType;
	}

	static Optional<FileType> detect(byte[] content) {
		return Arrays.stream(values())
				.filter(type -> content.length >= type.signature.length
						&& Arrays.equals(content, 0, type.signature.length, type.signature, 0, type.signature.length))
				.findFirst();
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/documents/ClaimDocument.java`:

```java
package com.protectyou.workbench.documents;

import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** A file attached to a claim. storagePath is relative to workbench.documents.root and never shown to users. */
@Entity
@Table(name = "document")
public class ClaimDocument {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long claimId;

	private String fileName;

	private String contentType;

	private long sizeBytes;

	@Enumerated(EnumType.STRING)
	private DocumentCategory category;

	private String storagePath;

	private Long uploadedBy;

	private Instant uploadedAt;

	protected ClaimDocument() {
	}

	ClaimDocument(long claimId, String fileName, String contentType, long sizeBytes, DocumentCategory category,
			String storagePath, long uploadedBy, Instant uploadedAt) {
		this.claimId = claimId;
		this.fileName = fileName;
		this.contentType = contentType;
		this.sizeBytes = sizeBytes;
		this.category = category;
		this.storagePath = storagePath;
		this.uploadedBy = uploadedBy;
		this.uploadedAt = uploadedAt;
	}

	public Long getId() {
		return id;
	}

	public String getFileName() {
		return fileName;
	}

	public String getContentType() {
		return contentType;
	}

	public long getSizeBytes() {
		return sizeBytes;
	}

	public DocumentCategory getCategory() {
		return category;
	}

	public String getStoragePath() {
		return storagePath;
	}

	public Long getUploadedBy() {
		return uploadedBy;
	}

	public Instant getUploadedAt() {
		return uploadedAt;
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/documents/ClaimDocumentRepository.java`:

```java
package com.protectyou.workbench.documents;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

interface ClaimDocumentRepository extends JpaRepository<ClaimDocument, Long> {

	List<ClaimDocument> findByClaimIdOrderByUploadedAtDescIdDesc(Long claimId);
}
```

Create `backend/src/main/java/com/protectyou/workbench/documents/DocumentStorage.java`:

```java
package com.protectyou.workbench.documents;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * Files on local disk (design.md section 3). Names are generated, so an uploaded file name never becomes part of a
 * path; paths are relative to the root and checked to stay inside it.
 */
@Component
class DocumentStorage {

	private final Path root;

	DocumentStorage(@Value("${workbench.documents.root}") Path root) {
		this.root = root.toAbsolutePath().normalize();
	}

	/** Saves the bytes under a new name in the claim's folder. Returns the path relative to the root. */
	String save(long claimId, byte[] content) {
		String relative = claimId + "/" + UUID.randomUUID();
		Path target = resolve(relative);
		try {
			Files.createDirectories(target.getParent());
			Files.write(target, content, StandardOpenOption.CREATE_NEW);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return relative;
	}

	Resource read(String relative) {
		return new FileSystemResource(resolve(relative));
	}

	boolean exists(String relative) {
		return Files.exists(resolve(relative));
	}

	void delete(String relative) {
		try {
			Files.deleteIfExists(resolve(relative));
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private Path resolve(String relative) {
		Path path = root.resolve(relative).normalize();
		if (!path.startsWith(root)) {
			throw new IllegalArgumentException("Storage path escapes the documents folder: " + relative);
		}
		return path;
	}
}
```

- [ ] **Step 3: Errors, service and endpoints**

Create `backend/src/main/java/com/protectyou/workbench/documents/FileTooLargeException.java`:

```java
package com.protectyou.workbench.documents;

import org.springframework.http.HttpStatus;
import org.springframework.util.unit.DataSize;

import com.protectyou.workbench.shared.error.ApiException;

final class FileTooLargeException extends ApiException {

	FileTooLargeException(DataSize limit) {
		super("Files can be up to " + limit.toMegabytes() + " MB");
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.CONTENT_TOO_LARGE;
	}

	@Override
	public String code() {
		return "FILE_TOO_LARGE";
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/documents/UnsupportedFileTypeException.java`:

```java
package com.protectyou.workbench.documents;

import org.springframework.http.HttpStatus;

import com.protectyou.workbench.shared.error.ApiException;

final class UnsupportedFileTypeException extends ApiException {

	UnsupportedFileTypeException() {
		super("Only PDF, JPEG and PNG files can be uploaded");
	}

	@Override
	public HttpStatus status() {
		return HttpStatus.UNSUPPORTED_MEDIA_TYPE;
	}

	@Override
	public String code() {
		return "UNSUPPORTED_FILE_TYPE";
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/documents/DocumentResponse.java`:

```java
package com.protectyou.workbench.documents;

import java.time.Instant;

import com.protectyou.workbench.shared.adjuster.Adjuster;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;

public record DocumentResponse(
		long id,
		String fileName,
		String contentType,
		long sizeBytes,
		DocumentCategory category,
		AdjusterResponse uploadedBy,
		Instant uploadedAt) {

	static DocumentResponse from(ClaimDocument document, Adjuster uploader) {
		return new DocumentResponse(document.getId(), document.getFileName(), document.getContentType(),
				document.getSizeBytes(), document.getCategory(), new AdjusterResponse(uploader.getId(), uploader.getName()),
				document.getUploadedAt());
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/documents/DocumentService.java`:

```java
package com.protectyou.workbench.documents;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import com.protectyou.workbench.claims.ClaimDirectory;
import com.protectyou.workbench.shared.adjuster.Adjuster;
import com.protectyou.workbench.shared.adjuster.AdjusterRepository;
import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;
import com.protectyou.workbench.shared.error.NotFoundException;

/** A claim's documents (design.md section 5). Each record and its file are kept in step. */
@Service
public class DocumentService {

	private final ClaimDocumentRepository documents;
	private final DocumentStorage storage;
	private final ClaimDirectory claims;
	private final AdjusterRepository adjusters;
	private final Clock clock;
	private final DataSize maxFileSize;

	DocumentService(ClaimDocumentRepository documents, DocumentStorage storage, ClaimDirectory claims,
			AdjusterRepository adjusters, Clock clock,
			@Value("${spring.servlet.multipart.max-file-size}") DataSize maxFileSize) {
		this.documents = documents;
		this.storage = storage;
		this.claims = claims;
		this.adjusters = adjusters;
		this.clock = clock;
		this.maxFileSize = maxFileSize;
	}

	@Transactional(readOnly = true)
	public List<DocumentResponse> list(long claimId) {
		claims.get(claimId);
		List<ClaimDocument> rows = documents.findByClaimIdOrderByUploadedAtDescIdDesc(claimId);
		Map<Long, Adjuster> uploaders = adjusters.findAllById(rows.stream().map(ClaimDocument::getUploadedBy).distinct().toList())
				.stream().collect(Collectors.toMap(Adjuster::getId, Function.identity()));
		return rows.stream().map(row -> DocumentResponse.from(row, uploaders.get(row.getUploadedBy()))).toList();
	}

	/** Stores the file, then the record. If the transaction rolls back, the file is deleted again. */
	@Transactional
	public DocumentResponse upload(long claimId, MultipartFile file, DocumentCategory category, CurrentAdjuster adjuster) {
		claims.get(claimId);
		if (file.getSize() > maxFileSize.toBytes()) {
			throw new FileTooLargeException(maxFileSize);
		}
		byte[] content = bytesOf(file);
		FileType type = FileType.detect(content).orElseThrow(UnsupportedFileTypeException::new);

		String path = storage.save(claimId, content);
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status == STATUS_ROLLED_BACK) {
					storage.delete(path);
				}
			}
		});
		ClaimDocument document = documents.save(new ClaimDocument(claimId, displayName(file.getOriginalFilename()),
				type.contentType(), content.length, category, path, adjuster.id(), clock.instant()));
		return DocumentResponse.from(document, adjusters.findById(adjuster.id()).orElseThrow());
	}

	@Transactional(readOnly = true)
	public DocumentContent content(long documentId) {
		ClaimDocument document = find(documentId);
		return new DocumentContent(document.getFileName(), document.getContentType(), storage.read(document.getStoragePath()));
	}

	/** Removes the record, then the file. If the file can't be deleted, the record stays (the transaction rolls back). */
	@Transactional
	public void delete(long documentId) {
		ClaimDocument document = find(documentId);
		documents.delete(document);
		documents.flush();
		storage.delete(document.getStoragePath());
	}

	public record DocumentContent(String fileName, String contentType, Resource file) {
	}

	private ClaimDocument find(long documentId) {
		return documents.findById(documentId).orElseThrow(() -> new NotFoundException("document", documentId));
	}

	/** The uploaded name without any folder part, for display and downloads only. */
	private static String displayName(String original) {
		String name = original == null ? "" : original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1).strip();
		return name.isEmpty() ? "document" : name;
	}

	private static byte[] bytesOf(MultipartFile file) {
		try {
			return file.getBytes();
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/documents/DocumentController.java`:

```java
package com.protectyou.workbench.documents;

import java.nio.charset.StandardCharsets;
import java.util.List;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;
import com.protectyou.workbench.shared.error.ValidationFailedException;

/** Claim documents (design.md section 5). */
@RestController
@RequestMapping("/api/v1")
class DocumentController {

	private final DocumentService documents;

	DocumentController(DocumentService documents) {
		this.documents = documents;
	}

	@GetMapping("/claims/{claimId}/documents")
	List<DocumentResponse> listDocuments(@PathVariable long claimId, CurrentAdjuster adjuster) {
		return documents.list(claimId);
	}

	/** Both parts are checked here, so a missing one gets the same VALIDATION_FAILED body as any invalid field. */
	@PostMapping(value = "/claims/{claimId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	DocumentResponse uploadDocument(@PathVariable long claimId, CurrentAdjuster adjuster,
			@Parameter(required = true, description = "PDF, JPEG or PNG, up to 10 MB")
			@RequestParam(required = false) MultipartFile file,
			@Parameter(required = true, schema = @Schema(implementation = DocumentCategory.class))
			@RequestParam(required = false) String category) {
		if (file == null || file.isEmpty()) {
			throw new ValidationFailedException("file", "Choose a file to upload");
		}
		return documents.upload(claimId, file, parseCategory(category), adjuster);
	}

	@GetMapping(value = "/documents/{documentId}/content",
			produces = { MediaType.APPLICATION_PDF_VALUE, MediaType.IMAGE_JPEG_VALUE, MediaType.IMAGE_PNG_VALUE })
	ResponseEntity<Resource> downloadDocument(@PathVariable long documentId, CurrentAdjuster adjuster) {
		DocumentService.DocumentContent content = documents.content(documentId);
		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(content.contentType()))
				.header(HttpHeaders.CONTENT_DISPOSITION,
						ContentDisposition.attachment().filename(content.fileName(), StandardCharsets.UTF_8).build().toString())
				.body(content.file());
	}

	@DeleteMapping("/documents/{documentId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void deleteDocument(@PathVariable long documentId, CurrentAdjuster adjuster) {
		documents.delete(documentId);
	}

	private static DocumentCategory parseCategory(String category) {
		try {
			return DocumentCategory.valueOf(category);
		}
		catch (IllegalArgumentException | NullPointerException e) {
			throw new ValidationFailedException("category", "Must be PHOTO, ESTIMATE, POLICE_REPORT or OTHER");
		}
	}
}
```

In `ApiExceptionHandler.java`:
- Add the imports `org.springframework.web.multipart.MaxUploadSizeExceededException`, `org.springframework.beans.factory.annotation.Value` and `org.springframework.util.unit.DataSize`.
- Add a constructor that takes the limit:

```java
	private final DataSize maxFileSize;

	ApiExceptionHandler(@Value("${spring.servlet.multipart.max-file-size}") DataSize maxFileSize) {
		this.maxFileSize = maxFileSize;
	}

	/** Spring's upload parser stopped an oversize file before it reached DocumentService: same code and message. */
	@Override
	protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONTENT_TOO_LARGE,
				"Files can be up to " + maxFileSize.toMegabytes() + " MB");
		problem.setProperty("code", "FILE_TOO_LARGE");
		return handleExceptionInternal(ex, problem, headers, HttpStatus.CONTENT_TOO_LARGE, request);
	}
```

- [ ] **Step 4: Run the tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest=DocumentApiTest`

Expected: `Tests run: 9, Failures: 0, Errors: 0`.

- [ ] **Step 5: Contract and full suite**

```bash
cd backend && ./mvnw -q test -Dtest=OpenApiContractTest -Dcontract.update=true
cd ../frontend && npm run gen:api && npm run build
cd ../backend && ./mvnw verify
```

Expected: backend `Tests run: 147, Failures: 0, Errors: 0`; the contract diff only adds entries.

**Check the contract:** `uploadDocument` should have a `multipart/form-data` request body with `file` (binary) and `category` (the four values). If springdoc lists `file` or `category` as query parameters instead, describe the body explicitly on the method instead:
- Remove the two `@Parameter` annotations.
- Add `@io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(mediaType = MediaType.MULTIPART_FORM_DATA_VALUE, schema = @Schema(implementation = DocumentUploadForm.class)))`.
- `DocumentUploadForm` is a record used only for the contract: `record DocumentUploadForm(@Schema(type = "string", format = "binary") String file, DocumentCategory category)`.

Then regenerate the contract again, and note it in the journal.

- [ ] **Step 6: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add .gitignore backend contract frontend/src/api/schema.ts JOURNAL.md
git commit -m "Upload, list, download and delete claim documents"
```

---

### Task 2: Documents panel, and the real-app check

**Files:**
- Modify: `frontend/src/api/client.ts` (`sendForm`, `getBlob`, `sendDelete`)
- Modify: `frontend/src/shared/format.ts`, `frontend/src/shared/format.test.ts` (`formatFileSize`)
- Modify: `frontend/src/shared/labels.ts` (`DocumentCategory`, `documentCategoryLabel`)
- Modify: `frontend/src/features/claim/api.ts` (`ClaimDocument`, `useDocuments`, `useUploadDocument`, `useDeleteDocument`, `downloadDocument`)
- Modify: `frontend/src/features/claim/testFixtures.ts` (`demoDocuments`)
- Create: `frontend/src/features/claim/DocumentsPanel.tsx`
- Create: `frontend/src/features/claim/Documents.test.tsx`
- Modify: `frontend/src/features/claim/ClaimPage.tsx` (show the panel)
- Modify: `ClaimPage.test.tsx`, `StageChange.test.tsx`, `RecordAssessment.test.tsx`, `Messages.test.tsx` and `features/caseload/Caseload.test.tsx`: each whole-page setup answers `GET …/documents`
- Modify: `docs/plans/2026-12-16-roadmap.md` (shared names)

**Interfaces:**
- **Consumes:** the four document endpoints (Task 1).
- **Produces:**
  - `sendForm<T>(path, form)`, `getBlob(path)` and `sendDelete(path)`.
  - `formatFileSize(bytes)`.
  - `DocumentsPanel({ claimId })`.

- [ ] **Step 1: Write the failing tests**

In `format.test.ts`, add `formatFileSize` to the import and:

```ts
describe('formatFileSize', () => {
  it('uses the largest unit that keeps the number readable', () => {
    expect(formatFileSize(820)).toBe('820 B')
    expect(formatFileSize(34_816)).toBe('34 KB')
    expect(formatFileSize(2_516_582)).toBe('2.4 MB')
  })
})
```

In `testFixtures.ts`, add `type ClaimDocument` to the import from `./api`, and:

```ts
export const demoDocuments: ClaimDocument[] = [
  {
    id: 7,
    fileName: 'rear-damage.jpg',
    contentType: 'image/jpeg',
    sizeBytes: 2_516_582,
    category: 'PHOTO',
    uploadedBy: { id: 1, name: 'Ananya Rao' },
    uploadedAt: '2026-12-05T05:00:00Z',
  },
]
```

Create `frontend/src/features/claim/Documents.test.tsx`:

```tsx
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { setStoredAdjusterId } from '../../shared/adjuster'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { DocumentsPanel } from './DocumentsPanel'
import { demoDocuments } from './testFixtures'

const pdf = () => new File(['%PDF-1.7'], 'police-report.pdf', { type: 'application/pdf' })
const fileInput = () => document.querySelector('input[type="file"]') as HTMLInputElement

// Mantine labels both the Select's input (combobox) and its option list "Category", so query by role.
async function chooseCategory(user: ReturnType<typeof userEvent.setup>, label: string) {
  await user.click(screen.getByRole('combobox', { name: 'Category' }))
  await user.click(await screen.findByRole('option', { name: label }))
}

describe('DocumentsPanel', () => {
  beforeEach(() => setStoredAdjusterId(1))
  afterEach(() => vi.restoreAllMocks())

  it('lists documents with their category, size and who uploaded them', async () => {
    server.use(http.get('/api/v1/claims/12/documents', () => HttpResponse.json(demoDocuments)))
    renderWithProviders(<DocumentsPanel claimId={12} />)

    const row = (await screen.findByText('rear-damage.jpg')).closest('tr')!
    expect(within(row).getByText('Photo')).toBeInTheDocument()
    expect(within(row).getByText('2.4 MB')).toBeInTheDocument()
    expect(within(row).getByText(/^Ananya Rao/)).toBeInTheDocument()
  })

  it('uploads the chosen file with its category, with the button disabled until it finishes', async () => {
    const user = userEvent.setup()
    let release!: () => void
    const held = new Promise<void>((resolve) => (release = resolve))
    let listed = demoDocuments
    server.use(
      http.get('/api/v1/claims/12/documents', () => HttpResponse.json(listed)),
      http.post('/api/v1/claims/12/documents', async () => {
        await held
        listed = [{ ...demoDocuments[0], id: 8, fileName: 'police-report.pdf', category: 'POLICE_REPORT' }, ...demoDocuments]
        return HttpResponse.json(listed[0], { status: 201 })
      }),
    )
    // The test environment's fetch loses a File's name and bytes on the way to MSW (jsdom's File isn't Node's),
    // so check the form the app hands to fetch. Real browsers send it whole; the real-app check covers that.
    const fetchSpy = vi.spyOn(globalThis, 'fetch')
    renderWithProviders(<DocumentsPanel claimId={12} />)

    await user.upload(fileInput(), pdf())
    await chooseCategory(user, 'Police report')
    const button = screen.getByRole('button', { name: 'Upload' })
    await user.click(button)

    await waitFor(() => expect(button).toBeDisabled())
    const [, init] = fetchSpy.mock.calls.find(([, options]) => options?.method === 'POST')!
    const form = init!.body as FormData
    expect((form.get('file') as File).name).toBe('police-report.pdf')
    expect(form.get('category')).toBe('POLICE_REPORT')

    release()
    // A table cell, not just the text: the file picker also shows the chosen file's name.
    expect(await screen.findByRole('cell', { name: 'police-report.pdf' })).toBeInTheDocument()
  })

  it('says why an upload was refused', async () => {
    const user = userEvent.setup()
    server.use(
      http.get('/api/v1/claims/12/documents', () => HttpResponse.json([])),
      http.post('/api/v1/claims/12/documents', () =>
        HttpResponse.json(
          { status: 415, code: 'UNSUPPORTED_FILE_TYPE', detail: 'Only PDF, JPEG and PNG files can be uploaded' },
          { status: 415 },
        ),
      ),
    )
    renderWithProviders(<DocumentsPanel claimId={12} />)

    await user.upload(fileInput(), pdf())
    await chooseCategory(user, 'Other')
    await user.click(screen.getByRole('button', { name: 'Upload' }))

    expect(await screen.findByText('Only PDF, JPEG and PNG files can be uploaded')).toBeInTheDocument()
  })

  it('downloads a document with the adjuster header', async () => {
    const user = userEvent.setup()
    let headers: Headers | undefined
    server.use(
      http.get('/api/v1/claims/12/documents', () => HttpResponse.json(demoDocuments)),
      http.get('/api/v1/documents/7/content', ({ request }) => {
        headers = request.headers
        return new HttpResponse(new Blob(['jpeg']), { headers: { 'Content-Type': 'image/jpeg' } })
      }),
    )
    URL.createObjectURL = vi.fn(() => 'blob:document')
    URL.revokeObjectURL = vi.fn()
    let savedAs: string | undefined
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      savedAs = this.download
    })
    renderWithProviders(<DocumentsPanel claimId={12} />)

    await user.click(await screen.findByRole('button', { name: 'Download rear-damage.jpg' }))

    await waitFor(() => expect(savedAs).toBe('rear-damage.jpg'))
    expect(headers?.get('X-Adjuster-Id')).toBe('1')
  })

  it('deletes a document after confirming', async () => {
    const user = userEvent.setup()
    let deleted = false
    server.use(
      http.get('/api/v1/claims/12/documents', () => HttpResponse.json(deleted ? [] : demoDocuments)),
      http.delete('/api/v1/documents/7', () => {
        deleted = true
        return new HttpResponse(null, { status: 204 })
      }),
    )
    renderWithProviders(<DocumentsPanel claimId={12} />)

    await user.click(await screen.findByRole('button', { name: 'Delete rear-damage.jpg' }))
    await user.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Delete' }))

    expect(await screen.findByText('No documents yet')).toBeInTheDocument()
    expect(deleted).toBe(true)
  })
})
```

Run: `cd frontend && npm test`

Expected: FAIL. `./DocumentsPanel` can't be resolved, and `formatFileSize` isn't exported.

- [ ] **Step 2: Client helpers, size format, labels and hooks**

Add to `client.ts`:

```ts
/** POST a multipart form (file uploads). No Content-Type here: the browser sets it, with the part boundary. */
export async function sendForm<T>(path: string, form: FormData): Promise<T> {
  const response = await fetch(new URL(path, window.location.origin), { method: 'POST', headers: requestHeaders(), body: form })
  if (!response.ok) throw new ApiError(response.status, await readProblem(response))
  return (await response.json()) as T
}

/** GET a file. Accepts any type, since the server answers with the file's own content type. */
export async function getBlob(path: string): Promise<Blob> {
  const response = await fetch(new URL(path, window.location.origin), { headers: { ...requestHeaders(), Accept: '*/*' } })
  if (!response.ok) throw new ApiError(response.status, await readProblem(response))
  return response.blob()
}

/** DELETE a resource. The server answers 204 with no body. */
export async function sendDelete(path: string): Promise<void> {
  const response = await fetch(new URL(path, window.location.origin), { method: 'DELETE', headers: requestHeaders() })
  if (!response.ok) throw new ApiError(response.status, await readProblem(response))
}
```

Add to `format.ts`:

```ts
/** A file size for people: 820 B, 34 KB, 2.4 MB. */
export function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}
```

Add to `labels.ts`:

```ts
export type DocumentCategory = Schemas['DocumentResponse']['category']

export const documentCategoryLabel: Record<DocumentCategory, string> = {
  PHOTO: 'Photo',
  ESTIMATE: 'Repair estimate',
  POLICE_REPORT: 'Police report',
  OTHER: 'Other',
}
```

In `features/claim/api.ts`:
- Add `getBlob`, `sendDelete` and `sendForm` to the `../../api/client` import.
- Add `import type { DocumentCategory } from '../../shared/labels'`.
- Add:

```ts
export type ClaimDocument = components['schemas']['DocumentResponse']

export function useDocuments(claimId: number) {
  return useQuery({
    queryKey: ['claim', claimId, 'documents'],
    queryFn: ({ signal }) => getJson<ClaimDocument[]>(`/api/v1/claims/${claimId}/documents`, signal),
  })
}

export function useUploadDocument(claimId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ file, category }: { file: File; category: DocumentCategory }) => {
      const form = new FormData()
      form.append('file', file)
      form.append('category', category)
      return sendForm<ClaimDocument>(`/api/v1/claims/${claimId}/documents`, form)
    },
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['claim', claimId, 'documents'] }),
  })
}

export function useDeleteDocument(claimId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (documentId: number) => sendDelete(`/api/v1/documents/${documentId}`),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['claim', claimId, 'documents'] }),
  })
}

/** Downloads through fetch, so the adjuster header goes with it (a plain link can't send headers). */
export async function downloadDocument(doc: ClaimDocument): Promise<void> {
  const blob = await getBlob(`/api/v1/documents/${doc.id}/content`)
  const url = URL.createObjectURL(blob)
  const link = Object.assign(document.createElement('a'), { href: url, download: doc.fileName })
  link.click()
  URL.revokeObjectURL(url)
}
```

- [ ] **Step 3: The panel**

Create `frontend/src/features/claim/DocumentsPanel.tsx`:

```tsx
import { Alert, Badge, Button, FileInput, Group, Loader, Modal, Select, Stack, Table, Text } from '@mantine/core'
import { useState } from 'react'
import { formatDateTime, formatFileSize } from '../../shared/format'
import { documentCategoryLabel, type DocumentCategory } from '../../shared/labels'
import { Panel } from '../../shared/Panel'
import { downloadDocument, useDeleteDocument, useDocuments, useUploadDocument, type ClaimDocument } from './api'

/** Supporting documents (basic depth, ADR 0001): upload, list, download and delete. */
export function DocumentsPanel({ claimId }: { claimId: number }) {
  const documents = useDocuments(claimId)
  const upload = useUploadDocument(claimId)
  const remove = useDeleteDocument(claimId)
  const [file, setFile] = useState<File | null>(null)
  const [category, setCategory] = useState<DocumentCategory | null>(null)
  const [confirming, setConfirming] = useState<ClaimDocument | null>(null)
  const [downloadError, setDownloadError] = useState<string | null>(null)

  const download = (doc: ClaimDocument) => {
    setDownloadError(null)
    downloadDocument(doc).catch((error: Error) => setDownloadError(error.message))
  }

  return (
    <Panel title="Documents">
      <Stack>
        {documents.isPending && <Loader size="sm" aria-label="Loading documents" />}
        {documents.isError && (
          <Alert color="red" variant="light" title="Couldn't load documents">
            <Button size="xs" variant="light" onClick={() => void documents.refetch()}>
              Retry
            </Button>
          </Alert>
        )}
        {documents.isSuccess && documents.data.length === 0 && (
          <Text size="sm" c="dimmed">
            No documents yet
          </Text>
        )}
        {documents.isSuccess && documents.data.length > 0 && (
          <Table>
            <Table.Tbody>
              {documents.data.map((doc) => (
                <Table.Tr key={doc.id}>
                  <Table.Td>{doc.fileName}</Table.Td>
                  <Table.Td>
                    <Badge variant="light" color="gray">
                      {documentCategoryLabel[doc.category]}
                    </Badge>
                  </Table.Td>
                  <Table.Td>{formatFileSize(doc.sizeBytes)}</Table.Td>
                  <Table.Td>
                    <Text size="xs" c="dimmed">
                      {doc.uploadedBy.name} · {formatDateTime(doc.uploadedAt)}
                    </Text>
                  </Table.Td>
                  <Table.Td>
                    <Group gap="xs" justify="flex-end">
                      <Button size="compact-xs" variant="light" aria-label={`Download ${doc.fileName}`} onClick={() => download(doc)}>
                        Download
                      </Button>
                      <Button
                        size="compact-xs"
                        variant="subtle"
                        color="red"
                        aria-label={`Delete ${doc.fileName}`}
                        onClick={() => setConfirming(doc)}
                      >
                        Delete
                      </Button>
                    </Group>
                  </Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        )}
        {downloadError && (
          <Alert color="red" variant="light" title="Couldn't download">
            {downloadError}
          </Alert>
        )}

        <Group align="flex-end">
          <FileInput
            label="File"
            placeholder="PDF, JPEG or PNG, up to 10 MB"
            accept="application/pdf,image/jpeg,image/png"
            value={file}
            onChange={setFile}
            clearable
            w={260}
          />
          <Select
            label="Category"
            data={Object.entries(documentCategoryLabel).map(([value, label]) => ({ value, label }))}
            value={category}
            onChange={(value) => setCategory(value as DocumentCategory | null)}
            w={180}
          />
          <Button
            disabled={file === null || category === null}
            loading={upload.isPending}
            onClick={() => {
              if (file === null || category === null) return
              upload.mutate(
                { file, category },
                {
                  onSuccess: () => {
                    setFile(null)
                    setCategory(null)
                  },
                },
              )
            }}
          >
            Upload
          </Button>
        </Group>
        {upload.isError && (
          <Alert color="red" variant="light" title="Upload refused">
            {upload.error.message}
          </Alert>
        )}
      </Stack>

      {confirming && (
        <Modal opened onClose={() => setConfirming(null)} title="Delete document">
          <Stack>
            <Text size="sm">Delete {confirming.fileName}? This can&apos;t be undone.</Text>
            {remove.isError && (
              <Alert color="red" variant="light">
                {remove.error.message}
              </Alert>
            )}
            <Group justify="flex-end">
              <Button variant="default" onClick={() => setConfirming(null)}>
                Cancel
              </Button>
              <Button
                color="red"
                loading={remove.isPending}
                onClick={() => remove.mutate(confirming.id, { onSuccess: () => setConfirming(null) })}
              >
                Delete
              </Button>
            </Group>
          </Stack>
        </Modal>
      )}
    </Panel>
  )
}
```

In `ClaimPage.tsx`, import `DocumentsPanel` and put `<DocumentsPanel claimId={data.id} />` right after `<EstimatesPanel claimId={data.id} />`.

In every test that renders the whole claim page, add this next to the `…/assessments` handler:
- `ClaimPage.test.tsx` (2 places)
- `StageChange.test.tsx`
- `RecordAssessment.test.tsx`
- `Messages.test.tsx` (the simulated-reply test)
- `Caseload.test.tsx` (the round trip)

```ts
    http.get('/api/v1/claims/12/documents', () => HttpResponse.json([])),
```

An empty list renders no table, so tests that look for "the" table (repair estimates) still find exactly one.

In `docs/plans/2026-12-16-roadmap.md`, change the shared-names row to:

```markdown
| `getJson<T>(path, signal?)` / `sendJson<T>(method, path, body, headers?)` / `sendForm<T>(path, form)` / `getBlob(path)` / `sendDelete(path)` |
```

- [ ] **Step 4: Run tests, build and lint**

Run: `cd frontend && npm test && npm run build && ./node_modules/.bin/oxlint`

Expected: `Tests  59 passed (59)`, `✓ built in …`, and lint exits 0 with no warnings.

- [ ] **Step 5: Check it against the running app**

Restart the backend with this slice's code. The AI then checks with real files on MC-2026-0009, leaving MC-2026-0012 for the browser demo:
- **Round trip:** upload a small real PDF, list it, download it, and compare the bytes with the original.
- **Spring's own limit:** an 11 MB file must answer 413 `FILE_TOO_LARGE`. This is the path the tests can't reach.
- **Wrong type:** a text file named `.pdf` gives 415 `UNSUPPORTED_FILE_TYPE`.
- **Delete:** the document is deleted, and its file is gone from `backend/data/documents/9/`.

Nothing is left behind.

**My browser check:** attach a PDF to MC-2026-0012, download it again and open it, then delete it. While the upload runs, the Upload button should be disabled.

- [ ] **Step 6: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add frontend docs/plans/2026-12-16-roadmap.md JOURNAL.md
git commit -m "Add the documents panel: upload, download and delete"
```
