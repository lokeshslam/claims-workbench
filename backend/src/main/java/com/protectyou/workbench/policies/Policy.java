package com.protectyou.workbench.policies;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.protectyou.workbench.shared.Money;

@Entity
@Table(name = "policy")
public class Policy {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String number;

	private String holderName;

	private String vehicleRegistration;

	@Enumerated(EnumType.STRING)
	private CoverType coverType;

	private LocalDate startDate;

	private LocalDate endDate;

	@Enumerated(EnumType.STRING)
	private PolicyStatus status;

	private BigDecimal limitAmount;

	private BigDecimal excessAmount;

	/** char(3) in the schema, so tell Hibernate's schema validation not to expect varchar. */
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(length = 3)
	private String currency;

	protected Policy() {
	}

	PolicySummary toSummary() {
		return new PolicySummary(id, number, holderName, vehicleRegistration, coverType, startDate, endDate, status,
				new Money(limitAmount, currency), new Money(excessAmount, currency));
	}
}
