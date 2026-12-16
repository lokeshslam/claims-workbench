package com.protectyou.workbench;

import org.springframework.boot.SpringApplication;

public class TestClaimsWorkbenchApplication {

	public static void main(String[] args) {
		SpringApplication.from(ClaimsWorkbenchApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
