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
