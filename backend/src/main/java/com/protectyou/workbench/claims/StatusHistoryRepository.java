package com.protectyou.workbench.claims;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

interface StatusHistoryRepository extends JpaRepository<StatusHistory, Long> {

	List<StatusHistory> findByClaimIdOrderByChangedAtDescIdDesc(Long claimId);
}
