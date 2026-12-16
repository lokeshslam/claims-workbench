package com.protectyou.workbench.shared.adjuster;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "adjuster")
public class Adjuster {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false)
	private String name;

	protected Adjuster() {
	}

	public Long getId() {
		return id;
	}

	public String getName() {
		return name;
	}
}
