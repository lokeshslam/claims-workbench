package com.protectyou.workbench.claims;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import com.protectyou.workbench.policies.CoverType;
import com.protectyou.workbench.policies.LossType;
import com.protectyou.workbench.policies.PolicyStatus;

/**
 * Read-only SQL for the caseload. It joins the claim, policy, adjuster and latest estimate tables directly: the one
 * documented exception to "a module reads only its own tables" (design.md section 3), because sorting and totalling
 * by exposure across all claims needs one query. OUTSTANDING and POTENTIAL mirror Exposure.java; SampleDataTest
 * compares them on every sample claim.
 */
@Component
class CaseloadQuery {

	static final String OUTSTANDING = "case when c.status in ('DECLINED', 'CLOSED') then 0 "
			+ "else greatest(c.reserve_amount - c.paid_amount, 0) end";

	static final String POTENTIAL = "case when c.status in ('DECLINED', 'CLOSED') then 0 "
			+ "else greatest(p.limit_amount - p.excess_amount - c.paid_amount, 0) end";

	/** The only sort expressions allowed; request text never reaches the SQL. */
	static final Map<String, String> SORTS = Map.of(
			"age", "(now() - c.reported_at)",
			"outstanding", OUTSTANDING,
			"potential", POTENTIAL,
			"incidentDate", "c.incident_date");

	private final NamedParameterJdbcTemplate jdbc;

	CaseloadQuery(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	List<CaseloadRow> page(CaseloadFilter filter) {
		MapSqlParameterSource params = new MapSqlParameterSource()
				.addValue("size", filter.size())
				.addValue("offset", filter.page() * filter.size());
		String sql = """
				select c.id, c.number, c.claimant_name, c.type, c.status, c.currency, c.incident_date, c.reported_at,
				       c.loss_type, c.reserve_amount, a.id as adjuster_id, a.name as adjuster_name,
				       p.status as policy_status, p.start_date, p.end_date, p.cover_type, p.limit_amount, p.excess_amount,
				       e.amount as latest_estimate, %s as outstanding, %s as potential
				from claim c
				join policy p on p.id = c.policy_id
				join adjuster a on a.id = c.assigned_adjuster_id
				left join lateral (select re.amount from repair_estimate re where re.claim_id = c.id
				                   order by re.received_at desc, re.id desc limit 1) e on true
				""".formatted(OUTSTANDING, POTENTIAL)
				+ where(filter, params)
				+ " order by " + filter.sortExpression() + (filter.descending() ? " desc" : " asc") + ", c.id"
				+ " limit :size offset :offset";
		return jdbc.query(sql, params, CaseloadQuery::row);
	}

	long count(CaseloadFilter filter) {
		MapSqlParameterSource params = new MapSqlParameterSource();
		Long total = jdbc.queryForObject("select count(*) from claim c" + where(filter, params), params, Long.class);
		return total == null ? 0 : total;
	}

	/** Claim count per stage; stages with no claims are missing. assigneeId null means everyone. */
	Map<ClaimStatus, Long> statusCounts(Long assigneeId) {
		MapSqlParameterSource params = new MapSqlParameterSource("assignee", assigneeId);
		String where = assigneeId == null ? "" : " where c.assigned_adjuster_id = :assignee";
		Map<ClaimStatus, Long> counts = new EnumMap<>(ClaimStatus.class);
		jdbc.query("select c.status, count(*) as claims from claim c" + where + " group by c.status", params, rs -> {
			counts.put(ClaimStatus.valueOf(rs.getString("status")), rs.getLong("claims"));
		});
		return counts;
	}

	record CurrencyTotalRow(String currency, long claims, BigDecimal outstanding, BigDecimal potential) {
	}

	/** Exposure totals per currency, INR first, then alphabetical. Never adds currencies together. */
	List<CurrencyTotalRow> currencyTotals(Long assigneeId) {
		MapSqlParameterSource params = new MapSqlParameterSource("assignee", assigneeId);
		String where = assigneeId == null ? "" : " where c.assigned_adjuster_id = :assignee";
		String sql = """
				select c.currency, count(*) as claims, sum(%s) as outstanding, sum(%s) as potential
				from claim c join policy p on p.id = c.policy_id
				""".formatted(OUTSTANDING, POTENTIAL)
				+ where
				+ " group by c.currency order by case when c.currency = 'INR' then 0 else 1 end, c.currency";
		return jdbc.query(sql, params, (rs, rowNum) -> new CurrencyTotalRow(rs.getString("currency").trim(),
				rs.getLong("claims"), rs.getBigDecimal("outstanding"), rs.getBigDecimal("potential")));
	}

	/** Only the filters that are present become conditions, so no typed-null parameters reach Postgres. */
	private static String where(CaseloadFilter filter, MapSqlParameterSource params) {
		List<String> conditions = new ArrayList<>();
		conditions.add("c.status in (:statuses)");
		params.addValue("statuses", filter.statuses().stream().map(Enum::name).toList());
		if (filter.assigneeId() != null) {
			conditions.add("c.assigned_adjuster_id = :assignee");
			params.addValue("assignee", filter.assigneeId());
		}
		if (filter.type() != null) {
			conditions.add("c.type = :type");
			params.addValue("type", filter.type().name());
		}
		if (filter.search() != null) {
			conditions.add("(c.number ilike :search or c.claimant_name ilike :search)");
			params.addValue("search", "%" + escapeLike(filter.search()) + "%");
		}
		return " where " + String.join(" and ", conditions);
	}

	/** Treat % and _ in the search text literally. */
	private static String escapeLike(String text) {
		return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}

	private static CaseloadRow row(ResultSet rs, int rowNum) throws SQLException {
		return new CaseloadRow(
				rs.getLong("id"), rs.getString("number"), rs.getString("claimant_name"),
				ClaimType.valueOf(rs.getString("type")), ClaimStatus.valueOf(rs.getString("status")),
				rs.getString("currency").trim(), rs.getObject("incident_date", LocalDate.class),
				rs.getObject("reported_at", OffsetDateTime.class).toInstant(),
				LossType.valueOf(rs.getString("loss_type")), rs.getBigDecimal("reserve_amount"),
				rs.getLong("adjuster_id"), rs.getString("adjuster_name"),
				PolicyStatus.valueOf(rs.getString("policy_status")), rs.getObject("start_date", LocalDate.class),
				rs.getObject("end_date", LocalDate.class), CoverType.valueOf(rs.getString("cover_type")),
				rs.getBigDecimal("limit_amount"), rs.getBigDecimal("excess_amount"),
				rs.getBigDecimal("latest_estimate"), rs.getBigDecimal("outstanding"), rs.getBigDecimal("potential"));
	}
}
