package com.protectyou.workbench.claims;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.policies.CoverageChecker;
import com.protectyou.workbench.policies.CoverageFacts;
import com.protectyou.workbench.policies.Severity;
import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.MoneyResponse;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;
import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;
import com.protectyou.workbench.shared.error.ValidationFailedException;

/** The adjuster's caseload: validates the request, runs CaseloadQuery, adds each row's age and warning count. */
@Service
@Transactional(readOnly = true)
public class CaseloadService {

	private final CaseloadQuery query;
	private final Clock clock;

	CaseloadService(CaseloadQuery query, Clock clock) {
		this.query = query;
		this.clock = clock;
	}

	public CaseloadPageResponse list(CurrentAdjuster adjuster, String assignedTo, List<ClaimStatus> statuses,
			ClaimType type, String search, String sort, int page, int size) {
		if (page < 0) {
			throw new ValidationFailedException("page", "Must be 0 or more");
		}
		if (size < 1 || size > 100) {
			throw new ValidationFailedException("size", "Must be between 1 and 100");
		}
		String[] sortParts = sort.split(",", 2);
		String sortExpression = CaseloadQuery.SORTS.get(sortParts[0]);
		String direction = sortParts.length == 1 ? "desc" : sortParts[1];
		if (sortExpression == null || !(direction.equals("asc") || direction.equals("desc"))) {
			throw new ValidationFailedException("sort",
					"Must be age, outstanding, potential or incidentDate, optionally followed by ,asc or ,desc");
		}

		CaseloadFilter filter = new CaseloadFilter(assignee(adjuster, assignedTo),
				statuses == null || statuses.isEmpty() ? List.of(ClaimStatus.values()) : statuses, type,
				search == null || search.isBlank() ? null : search.strip(), sortExpression, direction.equals("desc"),
				page, size);
		long total = query.count(filter);
		List<ClaimSummaryResponse> items = query.page(filter).stream().map(this::summary).toList();
		return new CaseloadPageResponse(items, page, size, total, (int) ((total + size - 1) / size));
	}

	public WorkloadResponse workload(CurrentAdjuster adjuster, String assignedTo) {
		Long assigneeId = assignee(adjuster, assignedTo);
		Map<ClaimStatus, Long> counts = query.statusCounts(assigneeId);
		List<WorkloadResponse.StageCount> byStatus = Arrays.stream(ClaimStatus.values())
				.map(status -> new WorkloadResponse.StageCount(status, counts.getOrDefault(status, 0L)))
				.toList();
		List<WorkloadResponse.CurrencyTotals> totals = query.currencyTotals(assigneeId).stream()
				.map(row -> new WorkloadResponse.CurrencyTotals(row.currency(), row.claims(),
						MoneyResponse.of(money(row.outstanding(), row.currency())),
						MoneyResponse.of(money(row.potential(), row.currency()))))
				.toList();
		return new WorkloadResponse(byStatus, totals);
	}

	/** The adjuster whose claims to show, or null for everyone's. */
	static Long assignee(CurrentAdjuster adjuster, String assignedTo) {
		return switch (assignedTo) {
			case "me" -> adjuster.id();
			case "all" -> null;
			default -> throw new ValidationFailedException("assignedTo", "Must be me or all");
		};
	}

	private ClaimSummaryResponse summary(CaseloadRow row) {
		String currency = row.currency();
		Money latestEstimate = row.latestEstimate() == null ? null : money(row.latestEstimate(), currency);
		int warningCount = (int) CoverageChecker.check(new CoverageFacts(row.policyStatus(), row.policyStart(),
				row.policyEnd(), row.coverType(), money(row.limit(), currency), money(row.excess(), currency),
				row.incidentDate(), row.lossType(), latestEstimate, money(row.reserve(), currency),
				row.status().isBeforeDecision()))
				.stream().filter(warning -> warning.severity() == Severity.WARNING).count();

		return new ClaimSummaryResponse(row.id(), row.number(), row.claimantName(), row.type(), row.status(),
				row.incidentDate(), Duration.between(row.reportedAt(), clock.instant()).toDays(),
				new AdjusterResponse(row.adjusterId(), row.adjusterName()),
				MoneyResponse.of(money(row.outstanding(), currency)), MoneyResponse.of(money(row.potential(), currency)),
				warningCount);
	}

	static Money money(BigDecimal amount, String currency) {
		return new Money(amount, currency);
	}
}
