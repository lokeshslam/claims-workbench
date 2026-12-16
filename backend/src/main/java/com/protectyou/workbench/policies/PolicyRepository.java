package com.protectyou.workbench.policies;

import org.springframework.data.jpa.repository.JpaRepository;

/** Package-private: other modules go through PolicyService. */
interface PolicyRepository extends JpaRepository<Policy, Long> {
}
