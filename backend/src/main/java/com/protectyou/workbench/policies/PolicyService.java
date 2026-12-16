package com.protectyou.workbench.policies;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.shared.error.NotFoundException;

/** The policies module's public face. */
@Service
public class PolicyService {

	private final PolicyRepository policies;

	PolicyService(PolicyRepository policies) {
		this.policies = policies;
	}

	@Transactional(readOnly = true)
	public PolicySummary summary(long policyId) {
		return policies.findById(policyId)
				.map(Policy::toSummary)
				.orElseThrow(() -> new NotFoundException("policy", policyId));
	}
}
