package com.protectyou.workbench.documents;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The upload's multipart body, for the contract only. Without it springdoc lists category as a query parameter;
 * the controller still reads both parts with @RequestParam.
 */
record DocumentUploadForm(
		@Schema(type = "string", format = "binary", description = "PDF, JPEG or PNG, up to 10 MB") String file,
		DocumentCategory category) {
}
