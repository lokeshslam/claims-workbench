package com.protectyou.workbench.claims;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface ClaimRepository extends JpaRepository<Claim, Long> {

	Optional<Claim> findByNumber(String number);
}
