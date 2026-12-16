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
