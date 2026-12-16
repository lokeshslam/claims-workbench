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
