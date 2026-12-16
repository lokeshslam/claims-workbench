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
