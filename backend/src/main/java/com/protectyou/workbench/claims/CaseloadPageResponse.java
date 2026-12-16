package com.protectyou.workbench.claims;

import java.util.List;

public record CaseloadPageResponse(List<ClaimSummaryResponse> items, int page, int size, long totalItems, int totalPages) {
}
