package com.protectyou.workbench.messaging;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface RepairerMessageRepository extends JpaRepository<RepairerMessage, Long> {

	List<RepairerMessage> findByClaimIdOrderByCreatedAtAscIdAsc(Long claimId);

	Optional<RepairerMessage> findByClaimIdAndIdempotencyKey(Long claimId, String idempotencyKey);
}
