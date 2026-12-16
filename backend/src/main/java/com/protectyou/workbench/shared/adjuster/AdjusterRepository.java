package com.protectyou.workbench.shared.adjuster;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AdjusterRepository extends JpaRepository<Adjuster, Long> {

	List<Adjuster> findAllByOrderByNameAsc();
}
