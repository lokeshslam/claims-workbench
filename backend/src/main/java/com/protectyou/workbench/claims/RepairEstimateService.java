package com.protectyou.workbench.claims;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.shared.CurrencyMismatchException;
import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.error.NotFoundException;

/** Saves repair estimates for other modules: messaging, when a repairer's reply carries a revised estimate. */
@Service
public class RepairEstimateService {

	private final ClaimRepository claims;
	private final RepairEstimateRepository estimates;

	RepairEstimateService(ClaimRepository claims, RepairEstimateRepository estimates) {
		this.claims = claims;
		this.estimates = estimates;
	}

	/** The estimate must be in the claim's currency (ADR 0004). */
	@Transactional
	public void record(long claimId, long repairerId, Money amount, String description, Instant receivedAt) {
		Claim claim = claims.findById(claimId).orElseThrow(() -> new NotFoundException("claim", claimId));
		if (!amount.currency().equals(claim.getCurrency())) {
			throw new CurrencyMismatchException(claim.getCurrency(), amount.currency());
		}
		estimates.save(new RepairEstimate(claimId, repairerId, amount.amount(), description, receivedAt));
	}
}
