package com.protectyou.workbench;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

/**
 * Full application against a real Postgres (Testcontainers), with MockMvc.
 * Every test runs in a transaction that is rolled back afterwards, so tests never see each other's data.
 * All classes using this annotation share one Spring context and one database container.
 * The background message sender is off; tests call MessageDelivery.deliverDue themselves.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
		// Tests call MessageDelivery directly: a background sender can't see a test's uncommitted rows.
		"workbench.messaging.sender-enabled=false",
		// Short, so the slow-repairer test doesn't wait the real 3 s.
		"workbench.messaging.gateway-timeout=200ms",
		// Inside target/, so a clean build removes anything a test leaves behind.
		"workbench.documents.root=target/test-documents" })
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
public @interface IntegrationTest {
}
