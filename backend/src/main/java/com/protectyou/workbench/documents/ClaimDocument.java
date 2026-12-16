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
