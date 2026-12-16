package com.protectyou.workbench.claims;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.protectyou.workbench.policies.LossType;
import com.protectyou.workbench.shared.Money;

/**
 * A claim. Other modules' rows are referenced by id (policyId, repairerId, assignedAdjusterId),
 * not mapped as associations, so module boundaries stay explicit.
 */
@Entity
@Table(name = "claim")
public class Claim {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String number;

	@Enumerated(EnumType.STRING)
	private ClaimType type;

	@Enumerated(EnumType.STRING)
	private ClaimStatus status;

	@Enumerated(EnumType.STRING)
	private Market market;

	/** char(3) in the schema, so tell Hibernate's schema validation not to expect varchar. */
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(length = 3)
	private String currency;

	private Long policyId;

	private Long assignedAdjusterId;

	private Long repairerId;

	private String claimantName;

	private String claimantPhone;

	private String claimantEmail;

	private LocalDate incidentDate;

	private String incidentLocation;

	@Enumerated(EnumType.STRING)
	private LossType lossType;

	private String incidentDescription;

	private Instant reportedAt;

	private BigDecimal reserveAmount;

	private BigDecimal paidAmount;

	/** Detects conflicting edits (ADR 0015). */
	@Version
	private long version;

	private Long updatedBy;

	private Instant updatedAt;

	protected Claim() {
	}

	public Money reserve() {
		return new Money(reserveAmount, currency);
	}

	public Money paid() {
		return new Money(paidAmount, currency);
	}

	/** Records a stage change. The caller has already checked it against ClaimLifecycle. */
	void moveTo(ClaimStatus to, long adjusterId, Instant at) {
		status = to;
		updatedBy = adjusterId;
		updatedAt = at;
	}

	/** Releases the unpaid part of the reserve (Declined, Closed), so outstanding becomes zero. */
	void releaseReserve() {
		reserveAmount = paidAmount;
	}

	void addPayment(Money amount) {
		paidAmount = paid().plus(amount).amount();
	}

	/** Sets the reserve from an assessment. The caller has checked it against AssessmentRules. */
	void changeReserve(Money reserve, long adjusterId, Instant at) {
		reserveAmount = reserve.amount();
		updatedBy = adjusterId;
		updatedAt = at;
	}

	public Long getId() {
		return id;
	}

	public String getNumber() {
		return number;
	}

	public ClaimType getType() {
		return type;
	}

	public ClaimStatus getStatus() {
		return status;
	}

	public Market getMarket() {
		return market;
	}

	public String getCurrency() {
		return currency;
	}

	public Long getPolicyId() {
		return policyId;
	}

	public Long getAssignedAdjusterId() {
		return assignedAdjusterId;
	}

	public Long getRepairerId() {
		return repairerId;
	}

	public String getClaimantName() {
		return claimantName;
	}

	public String getClaimantPhone() {
		return claimantPhone;
	}

	public String getClaimantEmail() {
		return claimantEmail;
	}

	public LocalDate getIncidentDate() {
		return incidentDate;
	}

	public String getIncidentLocation() {
		return incidentLocation;
	}

	public LossType getLossType() {
		return lossType;
	}

	public String getIncidentDescription() {
		return incidentDescription;
	}

	public Instant getReportedAt() {
		return reportedAt;
	}

	public long getVersion() {
		return version;
	}

	public Long getUpdatedBy() {
		return updatedBy;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
