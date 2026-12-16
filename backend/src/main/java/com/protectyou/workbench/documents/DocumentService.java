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
