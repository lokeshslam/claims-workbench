package com.protectyou.workbench.assessments;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** Package-private: other modules go through AssessmentService. */
interface AssessmentRepository extends JpaRepository<Assessment, Long> {

	/** The current assessment: the newest one (assessments are append-only). */
	Optional<Assessment> findFirstByClaimIdOrderByCreatedAtDescIdDesc(Long claimId);

	List<Assessment> findByClaimIdOrderByCreatedAtDescIdDesc(Long claimId);
}
