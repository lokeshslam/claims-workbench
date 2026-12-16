package com.protectyou.workbench.claims;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface RepairEstimateRepository extends JpaRepository<RepairEstimate, Long> {

	List<RepairEstimate> findByClaimIdOrderByReceivedAtDescIdDesc(Long claimId);

	Optional<RepairEstimate> findFirstByClaimIdOrderByReceivedAtDescIdDesc(Long claimId);
}
