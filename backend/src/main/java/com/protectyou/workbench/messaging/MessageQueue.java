package com.protectyou.workbench.messaging;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** The Postgres-specific queue operations on repairer_message (ADR 0007), kept in one place. */
@Component
class MessageQueue {

	private final NamedParameterJdbcTemplate jdbc;
	private final EntityManager entityManager;

	MessageQueue(NamedParameterJdbcTemplate jdbc, EntityManager entityManager) {
		this.jdbc = jdbc;
		this.entityManager = entityManager;
	}

	/**
	 * Queues an outbound message, due at once, unless this claim already has a message with this key. A second
	 * insert with the same key, even a simultaneous one, waits for the first and then does nothing.
	 */
	void enqueue(long claimId, long repairerId, String body, String idempotencyKey, long adjusterId, Instant now) {
		jdbc.update("""
				insert into repairer_message (claim_id, repairer_id, direction, body, delivery_status, attempts,
				                              next_attempt_at, idempotency_key, created_by, created_at)
				values (:claimId, :repairerId, 'OUTBOUND', :body, 'SENDING', 0, :now, :key, :adjusterId, :now)
				on conflict (claim_id, idempotency_key) do nothing""",
				new MapSqlParameterSource()
						.addValue("claimId", claimId)
						.addValue("repairerId", repairerId)
						.addValue("body", body)
						.addValue("key", idempotencyKey)
						.addValue("adjusterId", adjusterId)
						.addValue("now", utc(now)));
	}

	/** Locks the oldest due message for the current transaction. Rows another instance has locked are skipped. */
	Optional<Long> lockNextDue(Instant now) {
		// Plain SQL doesn't make JPA write its pending changes first (a previous attempt, a Retry), so write them now.
		entityManager.flush();
		return jdbc.queryForList("""
				select id from repairer_message
				where delivery_status = 'SENDING' and next_attempt_at <= :now
				order by next_attempt_at, id
				limit 1
				for update skip locked""", Map.of("now", utc(now)), Long.class).stream().findFirst();
	}

	/** The Postgres driver takes OffsetDateTime, not Instant. */
	private static OffsetDateTime utc(Instant instant) {
		return instant.atOffset(ZoneOffset.UTC);
	}
}
