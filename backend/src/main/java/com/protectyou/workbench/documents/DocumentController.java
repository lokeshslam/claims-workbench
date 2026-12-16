package com.protectyou.workbench.documents;

import java.nio.charset.StandardCharsets;
import java.util.List;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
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

	/**
	 * Both parts are checked here, so a missing one gets the same VALIDATION_FAILED body as any invalid field.
	 * The contract describes the body with DocumentUploadForm; the parameters themselves are hidden from it.
	 */
	@PostMapping(value = "/claims/{claimId}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	@io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
			mediaType = MediaType.MULTIPART_FORM_DATA_VALUE, schema = @Schema(implementation = DocumentUploadForm.class)))
	DocumentResponse uploadDocument(@PathVariable long claimId, CurrentAdjuster adjuster,
			@Parameter(hidden = true) @RequestParam(required = false) MultipartFile file,
			@Parameter(hidden = true) @RequestParam(required = false) String category) {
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
