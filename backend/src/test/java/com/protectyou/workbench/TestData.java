package com.protectyou.workbench;

import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Inserts rows for integration tests. @IntegrationTest rolls every test's rows back afterwards. */
@Component
public class TestData {

	private static final AtomicInteger SEQUENCE = new AtomicInteger();

	private final JdbcTemplate jdbc;

	TestData(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public long adjuster(String name) {
		return jdbc.queryForObject("insert into adjuster (name) values (?) returning id", Long.class, name);
	}

	public long repairer(String name) {
		return jdbc.queryForObject("insert into repairer (name, city) values (?, 'Test City') returning id", Long.class, name);
	}

	/** A claim shaped like the demo claim MC-2026-0012 unless changed: under review, reserve ₹70,000, excess ₹5,000, limit ₹5,00,000. */
	public ClaimSpec claimFor(long adjusterId) {
		return new ClaimSpec(adjusterId);
	}

	public long insert(ClaimSpec spec) {
		int n = SEQUENCE.incrementAndGet();
		Long policyId = jdbc.queryForObject("""
				insert into policy (number, holder_name, cover_type, start_date, end_date, status,
				                    limit_amount, excess_amount, currency)
				values (?, 'Test Holder', ?, ?::date, ?::date, ?, ?::numeric, ?::numeric, ?)
				returning id""", Long.class,
				"POL-TEST-" + n, spec.coverType, spec.policyStart, spec.policyEnd, spec.policyStatus,
				spec.limit, spec.excess, spec.currency);
		return jdbc.queryForObject("""
				insert into claim (number, type, status, market, currency, policy_id, assigned_adjuster_id, repairer_id,
				                   claimant_name, incident_date, incident_location, loss_type, incident_description,
				                   reported_at, reserve_amount, paid_amount, updated_by)
				values (?, ?, ?, 'IN_NORTH', ?, ?, ?, ?, ?, ?::date, 'Test Road', ?, 'Test incident',
				        ?::timestamptz, ?::numeric, ?::numeric, ?)
				returning id""", Long.class,
				"MC-TEST-" + n, spec.type, spec.status, spec.currency, policyId, spec.adjusterId, spec.repairerId,
				spec.claimant, spec.incidentDate, spec.lossType, spec.reportedAt, spec.reserve, spec.paid, spec.updatedBy);
	}

	public String claimNumber(long claimId) {
		return jdbc.queryForObject("select number from claim where id = ?", String.class, claimId);
	}

	public void estimate(long claimId, long repairerId, String amount, String receivedAt) {
		jdbc.update("""
				insert into repair_estimate (claim_id, repairer_id, amount, description, received_at)
				values (?, ?, ?::numeric, 'Test estimate', ?::timestamptz)""", claimId, repairerId, amount, receivedAt);
	}

	/** An assessment with the given liability (ACCEPT, PARTIAL or DECLINE) and no approved amount. */
	public void assessment(long claimId, String liability, long adjusterId) {
		assessment(claimId, liability, "DECLINE".equals(liability) ? 0 : 100, "0.00", adjusterId);
	}

	public void assessment(long claimId, String liability, int liabilityPercent, String approvedAmount, long adjusterId) {
		jdbc.update("""
				insert into assessment (claim_id, liability, liability_percent, approved_amount, reserve_amount,
				                        created_by, created_at)
				values (?, ?, ?, ?::numeric, 0, ?, now())""",
				claimId, liability, liabilityPercent, approvedAmount, adjusterId);
	}

	public static final class ClaimSpec {

		private final long adjusterId;
		private Long repairerId;
		private String type = "MOTOR";
		private String claimant = "Test Claimant";
		private String reportedAt = "2026-12-02T14:00:00Z";
		private String status = "UNDER_REVIEW";
		private String currency = "INR";
		private String lossType = "OWN_DAMAGE";
		private String incidentDate = "2026-12-02";
		private String reserve = "70000.00";
		private String paid = "0.00";
		private String coverType = "COMPREHENSIVE";
		private String policyStatus = "ACTIVE";
		private String policyStart = "2026-04-01";
		private String policyEnd = "2027-03-31";
		private String limit = "500000.00";
		private String excess = "5000.00";
		private Long updatedBy;

		private ClaimSpec(long adjusterId) {
			this.adjusterId = adjusterId;
		}

		public ClaimSpec updatedBy(long adjusterId) {
			updatedBy = adjusterId;
			return this;
		}

		public ClaimSpec repairer(long id) {
			repairerId = id;
			return this;
		}

		public ClaimSpec status(String value) {
			status = value;
			return this;
		}

		public ClaimSpec lossType(String value) {
			lossType = value;
			return this;
		}

		public ClaimSpec reserve(String value) {
			reserve = value;
			return this;
		}

		public ClaimSpec paid(String value) {
			paid = value;
			return this;
		}

		public ClaimSpec type(String value) {
			type = value;
			return this;
		}

		public ClaimSpec claimant(String value) {
			claimant = value;
			return this;
		}

		public ClaimSpec reportedAt(String isoInstant) {
			reportedAt = isoInstant;
			return this;
		}

		public ClaimSpec incidentDate(String isoDate) {
			incidentDate = isoDate;
			return this;
		}

		/** The claim's and its policy's currency. */
		public ClaimSpec currency(String value) {
			currency = value;
			return this;
		}
	}
}
