package com.protectyou.workbench.claims;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.shared.error.NotFoundException;

/** Read-only claim lookups for other modules, so they never touch the claims tables (design.md section 3). */
@Service
@Transactional(readOnly = true)
public class ClaimDirectory {

	private final ClaimRepository claims;

	ClaimDirectory(ClaimRepository claims) {
		this.claims = claims;
	}

	public ClaimReference get(long claimId) {
		return claims.findById(claimId).map(ClaimDirectory::reference)
				.orElseThrow(() -> new NotFoundException("claim", claimId));
	}

	public Optional<ClaimReference> findByNumber(String number) {
		return claims.findByNumber(number).map(ClaimDirectory::reference);
	}

	private static ClaimReference reference(Claim claim) {
		return new ClaimReference(claim.getId(), claim.getNumber(), claim.getRepairerId(), claim.getCurrency());
	}
}
