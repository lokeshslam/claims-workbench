# Slice 7: Repairer Messaging — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The last step of the demo flow: the adjuster messages the claim's repairer. Sending returns at once, and delivery happens in the background with retries; a failing repairer ends in Failed with a Retry button. The repairer's reply comes back through an integration endpoint, and a revised estimate in the reply updates the claim's estimates and warnings.

**Architecture:**
- **New `messaging` module:** owns `repairer_message`, which is also the delivery queue (ADR 0007). Sending inserts one row with status Sending.
- **Background sender (`MessageDelivery`):** every 2 s it locks due rows with `FOR UPDATE SKIP LOCKED`, calls `RepairerGateway` with a timeout, and records Delivered, a retry time, or Failed.
- **Fake gateway:** `FakeRepairerGateway` stands in for the repairers' systems.
- **Link to the claims module:** messaging reaches claims through two new public classes in the claims module: `ClaimDirectory` (look up a claim's number, repairer and currency) and `RepairEstimateService` (save a revised estimate).

**Tech stack:** as before. **No new dependencies:**
- Spring's scheduler (`@EnableScheduling`) runs the sender.
- Java 25 virtual threads run the gateway call, so it can be timed out.
- Postgres's `insert … on conflict do nothing` makes repeated sends safe.

**Checked before writing this plan:**
- **Schema:** `repairer_message` already exists in `V1__schema.sql`, with the `unique (claim_id, idempotency_key)` constraint and a partial index on due Sending rows.
- **Seed data:** repairer 4 (Speedline Motors) is the always-failing one; claims 14 and 16 use it. Claim 14 has a seeded Failed message, ready for a Retry demo. Claim 12 has one delivered message and one reply.
- **Claims with no repairer:** 6 of the 25 sample claims have none.
- **Contract scope:** `springdoc.paths-to-match=/api/v1/**`, so the new endpoints under `/api/v1/messages` and `/api/v1/integrations/…` appear in the contract.
- **Test wiring:** integration tests find `@Component` classes in test sources (that's how `TestData` is registered), so a test gateway can replace the fake one.
- **Frontend tests:** four test files render the whole claim page with their own MSW handlers, and MSW rejects any request it doesn't expect. Each needs a messages handler once the panel exists.
- **Browser API:** `crypto.randomUUID` works in the frontend test environment (checked with a throwaway test, since deleted). Browsers only offer it on secure origins, which include `localhost`.
- **Test API:** `status().isUnprocessableContent()` is already what the existing tests use for 422.

## Global constraints

- **Endpoints** (design.md section 5):
  - `GET /api/v1/claims/{id}/messages`: the thread, oldest first.
  - `POST /api/v1/claims/{id}/messages`: `{body}` with an `Idempotency-Key` header. Returns **202** with the message in status Sending.
  - `POST /api/v1/messages/{id}/retry`: re-queues a Failed message, with attempts reset.
  - `POST /api/v1/integrations/repairers/{repairerId}/messages`: `{claimNumber, body, revisedEstimate?}`. The claim must be assigned to that repairer, and a revised estimate becomes a new `repair_estimate`.
- **Sender** (design.md section 6):
  - Runs every 2 s and attempts at most 10 due messages per run, using `FOR UPDATE SKIP LOCKED`.
  - Each gateway call times out after 3 s.
  - After a failure it waits 2, 4, 8, then 16 s; after 5 failed attempts the message is Failed, with the last error kept.
- **Fake gateway:** waits 0.5–1.5 s on each call and always fails for repairer 4.
- **Claim version:** messages don't change it (design.md section 4).
- **Polling:** the UI re-checks the thread every 3 s while any message is Sending, and stops when none are.
- **Way of working:** each task regenerates the contract if it changes the API (lesson from slice 6, entry 48), and adds its journal entry before asking to commit.

## Decisions made in this plan (confirm or change before Task 1)

1. **Repeated sends:** the insert is `insert … on conflict (claim_id, idempotency_key) do nothing`, followed by reading the row for that key.
   - **Two simultaneous sends** are settled by Postgres: the second insert waits for the first, then does nothing. Exactly one row exists, and there's no error to handle.
   - **A repeat** returns 202 with the original message, in whatever state it's in now.
   - **The same key with a different body** returns 422 `IDEMPOTENCY_KEY_REUSED`.
   - **A missing key** returns 400 `VALIDATION_FAILED` on `Idempotency-Key`.
2. **One message per transaction, up to 10 per run:** a row is locked only while its own delivery runs (at most 3 s), and a second app instance skips it.
   - **Delivery is at least once.** A call that timed out may still have reached the repairer, and the retry sends it again. Every delivery carries the message id, so a repairer's system could de-duplicate. This is recorded as a known gap.
3. **Tests drive the sender directly** with a chosen "now", so retry timing is tested without waiting 30 s.
   - **The 2-second schedule is off in tests:** a background thread can't see a test's uncommitted rows.
   - **A scripted test gateway** replaces the fake one in integration tests. `FakeRepairerGateway` gets its own unit tests.
   - **The schedule itself** is checked against the running app in Task 5.
4. **Messaging is allowed at every stage**, including Declined and Closed. A closed claim can still need a word with the repairer.
5. **Claims without a repairer** (6 of 25): sending is refused with 422 `NO_REPAIRER` (new code). The panel says no repairer is assigned instead of showing the message box.
6. **Retry** works only on a Failed message; anything else gets 422 `MESSAGE_NOT_FAILED` (new code). It resets attempts, clears the error, and the message is due at once.
7. **Inbound replies:**
   - **No adjuster header:** the repairer's system calls the endpoint. Caller authentication is a known gap already recorded in ADR 0007.
   - **Errors:** an unknown repairer or claim number gives 404. A claim assigned to a different repairer gives 422 `WRONG_REPAIRER` (new code).
   - **`revisedEstimate`** is `{amount, currency}` and must be in the claim's currency (422 `CURRENCY_MISMATCH`). The reply text becomes the estimate's description.
   - **One transaction:** the reply and its estimate are saved together, so a refused estimate stores nothing.
8. **Frontend:**
   - **Draft keys:** a new idempotency key is made whenever the draft text changes, and kept when the same text is sent again after a failure.
   - **Polling:** re-checking every 3 s while anything is Sending is a small function with its own test, rather than a test with fake timers.
   - **Panel position:** the Messages panel sits between Assessment and History, following the demo flow.
   - **After a simulated reply,** the whole claim reloads, so a new warning shows at once.

**Expected test counts:** backend 113 → 138, frontend 45 → 53. **Estimate:** 75 min. The roadmap had 45 min, but this plan has 5 tasks. If time is short, the design's cut order (section 9) drops inbound replies (Tasks 3 and 5) before anything else in this slice.

---

### Task 1: Send and list messages

**Files:**
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/ClaimRepository.java` (`findByNumber`)
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimReference.java`
- Create: `backend/src/main/java/com/protectyou/workbench/claims/ClaimDirectory.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/MessageDirection.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/DeliveryStatus.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/RepairerMessage.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/RepairerMessageRepository.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/MessageQueue.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/MessageRequest.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/MessageResponse.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/MessageService.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/MessageController.java`
- Create: `backend/src/test/java/com/protectyou/workbench/messaging/MessageApiTest.java`
- Modify: `contract/openapi.json`, `frontend/src/api/schema.ts` (regenerated), `docs/design.md` (error code)

**Interfaces:**
- **Produces:**
  - `GET /api/v1/claims/{claimId}/messages` (operationId `listMessages`) and `POST /api/v1/claims/{claimId}/messages` (`sendMessage`).
  - `MessageResponse {id, direction, body, status, attempts, lastError?, sentBy?, repairer, createdAt, deliveredAt?}`.
  - `ClaimDirectory.get(long)` and `ClaimDirectory.findByNumber(String)`, returning `ClaimReference(id, number, repairerId?, currency)`.
  - `MessageQueue.enqueue(...)` and `MessageQueue.lockNextDue(Instant)`.
  - The `RepairerMessage` entity, with getters only.
  - `MessageService.view(RepairerMessage)`.

- [ ] **Step 1: Write the failing API tests**

Create `backend/src/test/java/com/protectyou/workbench/messaging/MessageApiTest.java`:

```java
package com.protectyou.workbench.messaging;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.protectyou.workbench.IntegrationTest;
import com.protectyou.workbench.TestData;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
class MessageApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	long ananya;
	long repairer;
	long claimId;

	@BeforeEach
	void setUp() {
		ananya = data.adjuster("Ananya Test");
		repairer = data.repairer("Sharma Test Works");
		claimId = data.insert(data.claimFor(ananya).repairer(repairer));
	}

	@Test
	void queuesAMessageForDelivery() throws Exception {
		send("Please share photos of the rear panel.", "draft-1")
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.direction").value("OUTBOUND"))
				.andExpect(jsonPath("$.body").value("Please share photos of the rear panel."))
				.andExpect(jsonPath("$.status").value("SENDING"))
				.andExpect(jsonPath("$.attempts").value(0))
				.andExpect(jsonPath("$.sentBy.name").value("Ananya Test"))
				.andExpect(jsonPath("$.repairer.name").value("Sharma Test Works"))
				.andExpect(jsonPath("$.deliveredAt").value(nullValue()));
	}

	@Test
	void listsTheThreadOldestFirst() throws Exception {
		send("First", "draft-1");
		send("Second", "draft-2");

		thread().andExpect(status().isOk()).andExpect(jsonPath("$[*].body").value(contains("First", "Second")));
	}

	@Test
	void returnsTheOriginalMessageWhenASendIsRepeated() throws Exception {
		String first = send("Please share photos.", "draft-1").andReturn().getResponse().getContentAsString();
		long id = ((Number) JsonPath.read(first, "$.id")).longValue();

		send("Please share photos.", "draft-1")
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.id").value(id));
		thread().andExpect(jsonPath("$.length()").value(1));
	}

	@Test
	void refusesAKeyReusedForADifferentMessage() throws Exception {
		send("Please share photos.", "draft-1");

		send("Something else entirely.", "draft-1")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
	}

	@Test
	void requiresAnIdempotencyKey() throws Exception {
		mockMvc.perform(post("/api/v1/claims/{id}/messages", claimId).header("X-Adjuster-Id", ananya)
				.contentType(MediaType.APPLICATION_JSON).content("{\"body\": \"Hello\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors[0].field").value("Idempotency-Key"));
	}

	@Test
	void refusesAnEmptyMessage() throws Exception {
		send("   ", "draft-1")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("body"));
	}

	@Test
	void refusesAClaimWithNoRepairer() throws Exception {
		claimId = data.insert(data.claimFor(ananya));

		send("Hello", "draft-1")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("NO_REPAIRER"));
	}

	@Test
	void refusesAnUnknownClaim() throws Exception {
		claimId = 999999;

		send("Hello", "draft-1")
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No claim with id 999999"));
	}

	private ResultActions send(String body, String key) throws Exception {
		return mockMvc.perform(post("/api/v1/claims/{id}/messages", claimId)
				.header("X-Adjuster-Id", ananya)
				.header("Idempotency-Key", key)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"body\": \"" + body + "\"}"));
	}

	private ResultActions thread() throws Exception {
		return mockMvc.perform(get("/api/v1/claims/{id}/messages", claimId).header("X-Adjuster-Id", ananya));
	}
}
```

Run: `cd backend && ./mvnw -q test -Dtest=MessageApiTest`

Expected: FAIL. All 8 tests fail with 404, because no handler is mapped yet. The "unknown claim" test asserts the detail text, so a 404 from Spring itself doesn't pass it (the slice 4 lesson).

- [ ] **Step 2: Claims lookups for other modules**

In `ClaimRepository.java`, add `import java.util.Optional;` and:

```java
	Optional<Claim> findByNumber(String number);
```

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimReference.java`:

```java
package com.protectyou.workbench.claims;

/** What other modules need to know about a claim. repairerId is null when no repairer is assigned. */
public record ClaimReference(long id, String number, Long repairerId, String currency) {
}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/ClaimDirectory.java`:

```java
package com.protectyou.workbench.claims;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.shared.error.NotFoundException;

/** Read-only claim lookups for other modules, so they never touch the claims tables (design.md section 3). */
@Service
@Transactional(readOnly = true)
public class ClaimDirectory {

	private final ClaimRepository claims;

	ClaimDirectory(ClaimRepository claims) {
		this.claims = claims;
	}

	public ClaimReference get(long claimId) {
		return claims.findById(claimId).map(ClaimDirectory::reference)
				.orElseThrow(() -> new NotFoundException("claim", claimId));
	}

	public Optional<ClaimReference> findByNumber(String number) {
		return claims.findByNumber(number).map(ClaimDirectory::reference);
	}

	private static ClaimReference reference(Claim claim) {
		return new ClaimReference(claim.getId(), claim.getNumber(), claim.getRepairerId(), claim.getCurrency());
	}
}
```

- [ ] **Step 3: The message and its queue**

Create `backend/src/main/java/com/protectyou/workbench/messaging/MessageDirection.java`:

```java
package com.protectyou.workbench.messaging;

public enum MessageDirection {
	OUTBOUND, INBOUND
}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/DeliveryStatus.java`:

```java
package com.protectyou.workbench.messaging;

/** Outbound messages go Sending → Delivered, or Sending → Failed after 5 attempts. Inbound ones are Received. */
public enum DeliveryStatus {
	SENDING, DELIVERED, FAILED, RECEIVED
}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/RepairerMessage.java`:

```java
package com.protectyou.workbench.messaging;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A message to or from the claim's repairer. The row is also the delivery queue (ADR 0007): an outbound message is
 * due while it is Sending and its next attempt time has passed.
 */
@Entity
@Table(name = "repairer_message")
public class RepairerMessage {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private Long claimId;

	private Long repairerId;

	@Enumerated(EnumType.STRING)
	private MessageDirection direction;

	private String body;

	@Enumerated(EnumType.STRING)
	@Column(name = "delivery_status")
	private DeliveryStatus status;

	private int attempts;

	private Instant nextAttemptAt;

	private String lastError;

	private String idempotencyKey;

	private Long createdBy;

	private Instant createdAt;

	private Instant deliveredAt;

	protected RepairerMessage() {
	}

	public Long getId() {
		return id;
	}

	public Long getClaimId() {
		return claimId;
	}

	public Long getRepairerId() {
		return repairerId;
	}

	public MessageDirection getDirection() {
		return direction;
	}

	public String getBody() {
		return body;
	}

	public DeliveryStatus getStatus() {
		return status;
	}

	public int getAttempts() {
		return attempts;
	}

	public String getLastError() {
		return lastError;
	}

	public Long getCreatedBy() {
		return createdBy;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getDeliveredAt() {
		return deliveredAt;
	}
}
```

The methods that change a message's delivery state come in Task 2 (sending) and Task 3 (`inbound`). Outbound rows are created by `MessageQueue`.

Create `backend/src/main/java/com/protectyou/workbench/messaging/RepairerMessageRepository.java`:

```java
package com.protectyou.workbench.messaging;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

interface RepairerMessageRepository extends JpaRepository<RepairerMessage, Long> {

	List<RepairerMessage> findByClaimIdOrderByCreatedAtAscIdAsc(Long claimId);

	Optional<RepairerMessage> findByClaimIdAndIdempotencyKey(Long claimId, String idempotencyKey);
}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/MessageQueue.java`:

```java
package com.protectyou.workbench.messaging;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/** The Postgres-specific queue operations on repairer_message (ADR 0007), kept in one place. */
@Component
class MessageQueue {

	private final NamedParameterJdbcTemplate jdbc;

	MessageQueue(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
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
```

- [ ] **Step 4: Request, response, service and endpoints**

Create `backend/src/main/java/com/protectyou/workbench/messaging/MessageRequest.java`:

```java
package com.protectyou.workbench.messaging;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MessageRequest(@NotBlank @Size(max = 2000) String body) {
}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/MessageResponse.java`:

```java
package com.protectyou.workbench.messaging;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

import com.protectyou.workbench.shared.adjuster.Adjuster;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;
import com.protectyou.workbench.shared.repairer.Repairer;
import com.protectyou.workbench.shared.repairer.RepairerResponse;

/** One message in the thread. sentBy is the adjuster for outbound messages and null for replies. */
public record MessageResponse(
		long id,
		MessageDirection direction,
		String body,
		DeliveryStatus status,
		int attempts,
		@Schema(nullable = true) String lastError,
		@Schema(nullable = true) AdjusterResponse sentBy,
		RepairerResponse repairer,
		Instant createdAt,
		@Schema(nullable = true) Instant deliveredAt) {

	static MessageResponse from(RepairerMessage message, Adjuster sender, Repairer repairer) {
		return new MessageResponse(message.getId(), message.getDirection(), message.getBody(), message.getStatus(),
				message.getAttempts(), message.getLastError(),
				sender == null ? null : new AdjusterResponse(sender.getId(), sender.getName()),
				RepairerResponse.from(repairer), message.getCreatedAt(), message.getDeliveredAt());
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/MessageService.java`:

```java
package com.protectyou.workbench.messaging;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.claims.ClaimDirectory;
import com.protectyou.workbench.claims.ClaimReference;
import com.protectyou.workbench.shared.adjuster.Adjuster;
import com.protectyou.workbench.shared.adjuster.AdjusterRepository;
import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;
import com.protectyou.workbench.shared.error.RuleViolationException;
import com.protectyou.workbench.shared.repairer.Repairer;
import com.protectyou.workbench.shared.repairer.RepairerRepository;

/** A claim's thread with its repairer (design.md section 5, ADR 0007). Sending only queues; MessageDelivery delivers. */
@Service
public class MessageService {

	private final RepairerMessageRepository messages;
	private final MessageQueue queue;
	private final ClaimDirectory claims;
	private final AdjusterRepository adjusters;
	private final RepairerRepository repairers;
	private final Clock clock;

	MessageService(RepairerMessageRepository messages, MessageQueue queue, ClaimDirectory claims,
			AdjusterRepository adjusters, RepairerRepository repairers, Clock clock) {
		this.messages = messages;
		this.queue = queue;
		this.claims = claims;
		this.adjusters = adjusters;
		this.repairers = repairers;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<MessageResponse> thread(long claimId) {
		claims.get(claimId);
		return views(messages.findByClaimIdOrderByCreatedAtAscIdAsc(claimId));
	}

	/**
	 * Queues a message to the claim's repairer and returns it, status Sending. A repeat with the same key returns the
	 * original message, whatever its status now; the same key with a different body is refused.
	 */
	@Transactional
	public MessageResponse send(long claimId, String body, String idempotencyKey, CurrentAdjuster adjuster) {
		ClaimReference claim = claims.get(claimId);
		if (claim.repairerId() == null) {
			throw new RuleViolationException("NO_REPAIRER", "Claim " + claim.number() + " has no repairer to message");
		}
		queue.enqueue(claimId, claim.repairerId(), body, idempotencyKey, adjuster.id(), clock.instant());
		RepairerMessage message = messages.findByClaimIdAndIdempotencyKey(claimId, idempotencyKey).orElseThrow();
		if (!message.getBody().equals(body)) {
			throw new RuleViolationException("IDEMPOTENCY_KEY_REUSED",
					"This Idempotency-Key was already used for a different message on this claim");
		}
		return view(message);
	}

	MessageResponse view(RepairerMessage message) {
		return views(List.of(message)).getFirst();
	}

	/** Looks up every sender and repairer once, not once per message. */
	private List<MessageResponse> views(List<RepairerMessage> rows) {
		Map<Long, Adjuster> senders = adjusters.findAllById(
				rows.stream().map(RepairerMessage::getCreatedBy).filter(Objects::nonNull).distinct().toList())
				.stream().collect(Collectors.toMap(Adjuster::getId, Function.identity()));
		Map<Long, Repairer> repairersById = repairers.findAllById(
				rows.stream().map(RepairerMessage::getRepairerId).distinct().toList())
				.stream().collect(Collectors.toMap(Repairer::getId, Function.identity()));
		return rows.stream()
				.map(row -> MessageResponse.from(row, senders.get(row.getCreatedBy()), repairersById.get(row.getRepairerId())))
				.toList();
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/MessageController.java`:

```java
package com.protectyou.workbench.messaging;

import java.util.List;

import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;
import com.protectyou.workbench.shared.error.ValidationFailedException;

/** The adjuster's side of repairer messaging (design.md section 5). */
@RestController
@RequestMapping("/api/v1")
class MessageController {

	private final MessageService messages;

	MessageController(MessageService messages) {
		this.messages = messages;
	}

	@GetMapping("/claims/{claimId}/messages")
	List<MessageResponse> listMessages(@PathVariable long claimId, CurrentAdjuster adjuster) {
		return messages.thread(claimId);
	}

	/**
	 * 202: the message is queued, and delivery happens in the background (ADR 0007). The header is checked here
	 * rather than by Spring, so a missing key gets the same VALIDATION_FAILED body as any other invalid field.
	 */
	@PostMapping("/claims/{claimId}/messages")
	@ResponseStatus(HttpStatus.ACCEPTED)
	MessageResponse sendMessage(@PathVariable long claimId, CurrentAdjuster adjuster,
			@Parameter(required = true, description = "One key per message draft. "
					+ "Sending the same draft again with the same key returns the original message.")
			@RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
			@Valid @RequestBody MessageRequest request) {
		if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 100) {
			throw new ValidationFailedException("Idempotency-Key",
					"Required, up to 100 characters: one key per message draft");
		}
		return messages.send(claimId, request.body().strip(), idempotencyKey, adjuster);
	}
}
```

- [ ] **Step 5: Run the tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest=MessageApiTest`

Expected: `Tests run: 8, Failures: 0, Errors: 0`.

- [ ] **Step 6: Contract, design, full suite**

```bash
cd backend && ./mvnw -q test -Dtest=OpenApiContractTest -Dcontract.update=true
cd ../frontend && npm run gen:api && npm run build
cd ../backend && ./mvnw verify
```

Expected: backend `Tests run: 121, Failures: 0, Errors: 0`. The contract diff should only add entries, and the frontend should build.

In `docs/design.md` section 5, the 422 row: replace `` `CURRENCY_MISMATCH`, `IDEMPOTENCY_KEY_REUSED` |`` with `` `CURRENCY_MISMATCH`, `IDEMPOTENCY_KEY_REUSED`, `NO_REPAIRER` |``.

- [ ] **Step 7: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add backend contract frontend/src/api/schema.ts docs/design.md JOURNAL.md
git commit -m "Send and list repairer messages, with idempotent sends"
```

---

### Task 2: Background delivery, retries and Retry

**Files:**
- Create: `backend/src/test/java/com/protectyou/workbench/messaging/RetryScheduleTest.java`
- Create: `backend/src/test/java/com/protectyou/workbench/messaging/FakeRepairerGatewayTest.java`
- Create: `backend/src/test/java/com/protectyou/workbench/messaging/TestRepairerGateway.java`
- Create: `backend/src/test/java/com/protectyou/workbench/messaging/MessageDeliveryTest.java`
- Modify: `backend/src/test/java/com/protectyou/workbench/IntegrationTest.java` (test properties)
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/RetrySchedule.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/messaging/RepairerMessage.java` (`markDelivered`, `recordFailedAttempt`, `requeue`)
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/MessagingProperties.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/MessagingConfig.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/RepairerGateway.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/RepairerDelivery.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/RepairerUnavailableException.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/FakeRepairerGateway.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/MessageDelivery.java`
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/MessageSendingSchedule.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/messaging/MessageService.java` (`retry`)
- Modify: `backend/src/main/java/com/protectyou/workbench/messaging/MessageController.java` (`POST /messages/{id}/retry`)
- Modify: `backend/src/main/resources/application.properties` (messaging settings)
- Modify: `contract/openapi.json`, `frontend/src/api/schema.ts` (regenerated), `docs/design.md` (error code, known gap)

**Interfaces:**
- **Consumes:**
  - `MessageQueue.lockNextDue`, the `RepairerMessage` entity and `ClaimDirectory.get` (Task 1).
  - The `Clock` bean (`ClockConfig`).
- **Produces:**
  - `MessageDelivery.deliverDue(Instant now)`, which returns how many messages it attempted.
  - `POST /api/v1/messages/{messageId}/retry` (operationId `retryMessage`).
  - The `RepairerGateway` interface.

- [ ] **Step 1: Write the failing tests**

Create `backend/src/test/java/com/protectyou/workbench/messaging/RetryScheduleTest.java`:

```java
package com.protectyou.workbench.messaging;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RetryScheduleTest {

	@Test
	void waitsTwiceAsLongAfterEachFailure() {
		assertThat(RetrySchedule.waitAfter(1)).contains(Duration.ofSeconds(2));
		assertThat(RetrySchedule.waitAfter(2)).contains(Duration.ofSeconds(4));
		assertThat(RetrySchedule.waitAfter(3)).contains(Duration.ofSeconds(8));
		assertThat(RetrySchedule.waitAfter(4)).contains(Duration.ofSeconds(16));
	}

	@Test
	void stopsAfterTheFifthFailure() {
		assertThat(RetrySchedule.waitAfter(5)).isEmpty();
	}
}
```

Create `backend/src/test/java/com/protectyou/workbench/messaging/FakeRepairerGatewayTest.java`:

```java
package com.protectyou.workbench.messaging;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FakeRepairerGatewayTest {

	private final FakeRepairerGateway gateway = new FakeRepairerGateway(new MessagingProperties(true,
			Duration.ofSeconds(3), new MessagingProperties.FakeGateway(4, Duration.ZERO, Duration.ZERO)));

	@Test
	void alwaysFailsForTheConfiguredRepairer() {
		assertThatThrownBy(() -> gateway.send(new RepairerDelivery(1, 4, "MC-2026-0014", "Hello")))
				.isInstanceOf(RepairerUnavailableException.class)
				.hasMessage("Repairer system unavailable");
	}

	@Test
	void deliversToEveryOtherRepairer() {
		assertThatCode(() -> gateway.send(new RepairerDelivery(1, 1, "MC-2026-0012", "Hello")))
				.doesNotThrowAnyException();
	}
}
```

Create `backend/src/test/java/com/protectyou/workbench/messaging/TestRepairerGateway.java`:

```java
package com.protectyou.workbench.messaging;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Replaces FakeRepairerGateway in integration tests (found by component scanning, like TestData). It answers at
 * once unless told otherwise, and fails only for repairers a test names. Tests call reset() first.
 */
@Component
@Primary
class TestRepairerGateway implements RepairerGateway {

	private final Set<Long> failing = ConcurrentHashMap.newKeySet();
	private final List<RepairerDelivery> sent = new CopyOnWriteArrayList<>();
	private volatile Duration delay = Duration.ZERO;

	void reset() {
		failing.clear();
		sent.clear();
		delay = Duration.ZERO;
	}

	void failFor(long repairerId) {
		failing.add(repairerId);
	}

	void answerAfter(Duration delay) {
		this.delay = delay;
	}

	List<RepairerDelivery> sent() {
		return List.copyOf(sent);
	}

	@Override
	public void send(RepairerDelivery delivery) {
		try {
			Thread.sleep(delay);
		}
		catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new RepairerUnavailableException("Delivery was interrupted");
		}
		if (failing.contains(delivery.repairerId())) {
			throw new RepairerUnavailableException("Repairer system unavailable");
		}
		sent.add(delivery);
	}
}
```

Create `backend/src/test/java/com/protectyou/workbench/messaging/MessageDeliveryTest.java`:

```java
package com.protectyou.workbench.messaging;

import java.time.Duration;
import java.time.Instant;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.protectyou.workbench.IntegrationTest;
import com.protectyou.workbench.TestData;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Drives the sender directly with a chosen "now"; the 2-second schedule is off in tests (IntegrationTest). */
@IntegrationTest
class MessageDeliveryTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	@Autowired
	MessageDelivery delivery;

	@Autowired
	TestRepairerGateway gateway;

	long ananya;
	long repairer;
	long claimId;

	@BeforeEach
	void setUp() {
		gateway.reset();
		ananya = data.adjuster("Ananya Test");
		repairer = data.repairer("Sharma Test Works");
		claimId = data.insert(data.claimFor(ananya).repairer(repairer));
	}

	@Test
	void deliversADueMessage() throws Exception {
		send("Please share photos.", "draft-1");

		assertThat(delivery.deliverDue(Instant.now())).isEqualTo(1);

		thread().andExpect(jsonPath("$[0].status").value("DELIVERED"))
				.andExpect(jsonPath("$[0].attempts").value(1))
				.andExpect(jsonPath("$[0].deliveredAt").isNotEmpty());
		assertThat(gateway.sent()).extracting(RepairerDelivery::body).containsExactly("Please share photos.");
	}

	@Test
	void triesAgainTwoSecondsAfterAFailure() throws Exception {
		gateway.failFor(repairer);
		send("Please share photos.", "draft-1");
		Instant now = Instant.now();

		delivery.deliverDue(now);

		thread().andExpect(jsonPath("$[0].status").value("SENDING"))
				.andExpect(jsonPath("$[0].attempts").value(1))
				.andExpect(jsonPath("$[0].lastError").value("Repairer system unavailable"));
		assertThat(delivery.deliverDue(now.plusMillis(1999))).isZero();
		assertThat(delivery.deliverDue(now.plusSeconds(2))).isEqualTo(1);
	}

	@Test
	void givesUpAfterFiveAttempts() throws Exception {
		gateway.failFor(repairer);
		send("Please share photos.", "draft-1");

		Instant last = failFiveTimes();

		thread().andExpect(jsonPath("$[0].status").value("FAILED"))
				.andExpect(jsonPath("$[0].attempts").value(5))
				.andExpect(jsonPath("$[0].lastError").value("Repairer system unavailable"));
		assertThat(delivery.deliverDue(last.plus(Duration.ofHours(1)))).isZero();
	}

	@Test
	void treatsASlowRepairerAsAFailedAttempt() throws Exception {
		gateway.answerAfter(Duration.ofMillis(500)); // tests time out after 200 ms (IntegrationTest)
		send("Please share photos.", "draft-1");

		delivery.deliverDue(Instant.now());

		thread().andExpect(jsonPath("$[0].status").value("SENDING"))
				.andExpect(jsonPath("$[0].attempts").value(1))
				.andExpect(jsonPath("$[0].lastError").value("No answer from the repairer's system within 200 ms"));
	}

	@Test
	void attemptsAtMostTenMessagesPerRun() throws Exception {
		for (int i = 0; i < 11; i++) {
			send("Message " + i, "draft-" + i);
		}
		Instant now = Instant.now();

		assertThat(delivery.deliverDue(now)).isEqualTo(10);
		assertThat(delivery.deliverDue(now)).isEqualTo(1);
	}

	@Test
	void retrySendsAFailedMessageAgain() throws Exception {
		gateway.failFor(repairer);
		long id = send("Please share photos.", "draft-1");
		failFiveTimes();
		gateway.reset();

		mockMvc.perform(post("/api/v1/messages/{id}/retry", id).header("X-Adjuster-Id", ananya))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.status").value("SENDING"))
				.andExpect(jsonPath("$.attempts").value(0))
				.andExpect(jsonPath("$.lastError").value(nullValue()));
		assertThat(delivery.deliverDue(Instant.now())).isEqualTo(1);
		thread().andExpect(jsonPath("$[0].status").value("DELIVERED"));
	}

	@Test
	void retriesOnlyFailedMessages() throws Exception {
		long id = send("Please share photos.", "draft-1");

		mockMvc.perform(post("/api/v1/messages/{id}/retry", id).header("X-Adjuster-Id", ananya))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("MESSAGE_NOT_FAILED"));
	}

	/** Runs the sender at each retry time until the fifth attempt has failed. Returns the last "now". */
	private Instant failFiveTimes() {
		Instant now = Instant.now();
		for (int wait : new int[] { 0, 2, 4, 8, 16 }) {
			now = now.plusSeconds(wait);
			assertThat(delivery.deliverDue(now)).isEqualTo(1);
		}
		return now;
	}

	private long send(String body, String key) throws Exception {
		String response = mockMvc.perform(post("/api/v1/claims/{id}/messages", claimId)
				.header("X-Adjuster-Id", ananya)
				.header("Idempotency-Key", key)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"body\": \"" + body + "\"}"))
				.andExpect(status().isAccepted())
				.andReturn().getResponse().getContentAsString();
		return ((Number) JsonPath.read(response, "$.id")).longValue();
	}

	private ResultActions thread() throws Exception {
		return mockMvc.perform(get("/api/v1/claims/{id}/messages", claimId).header("X-Adjuster-Id", ananya));
	}
}
```

In `IntegrationTest.java`, change `@SpringBootTest` to:

```java
@SpringBootTest(properties = {
		// Tests call MessageDelivery directly: a background sender can't see a test's uncommitted rows.
		"workbench.messaging.sender-enabled=false",
		// Short, so the slow-repairer test doesn't wait the real 3 s.
		"workbench.messaging.gateway-timeout=200ms" })
```

and add to its Javadoc: `The background message sender is off; tests call MessageDelivery.deliverDue themselves.`

Run: `cd backend && ./mvnw -q test -Dtest='RetryScheduleTest,FakeRepairerGatewayTest,MessageDeliveryTest'`

Expected: FAIL to compile. `RetrySchedule`, `MessagingProperties`, `FakeRepairerGateway`, `RepairerGateway`, `RepairerDelivery`, `RepairerUnavailableException` and `MessageDelivery` don't exist yet.

- [ ] **Step 2: Retry schedule, message state, settings and the gateway**

Create `backend/src/main/java/com/protectyou/workbench/messaging/RetrySchedule.java`:

```java
package com.protectyou.workbench.messaging;

import java.time.Duration;
import java.util.Optional;

/** How long to wait before the next delivery attempt (design.md section 6): 2, 4, 8, 16 s, then give up. */
final class RetrySchedule {

	static final int MAX_ATTEMPTS = 5;

	private RetrySchedule() {
	}

	/** The wait after this many failed attempts, or empty once the message should be marked Failed. */
	static Optional<Duration> waitAfter(int failedAttempts) {
		if (failedAttempts >= MAX_ATTEMPTS) {
			return Optional.empty();
		}
		return Optional.of(Duration.ofSeconds(1L << failedAttempts));
	}
}
```

In `RepairerMessage.java`, add below the protected constructor:

```java
	void markDelivered(Instant now) {
		attempts++;
		status = DeliveryStatus.DELIVERED;
		deliveredAt = now;
		nextAttemptAt = null;
		lastError = null;
	}

	/** Schedules the next attempt, or marks the message Failed once the retry schedule runs out (design.md section 6). */
	void recordFailedAttempt(String error, Instant now) {
		attempts++;
		lastError = error;
		RetrySchedule.waitAfter(attempts).ifPresentOrElse(
				wait -> nextAttemptAt = now.plus(wait),
				() -> {
					status = DeliveryStatus.FAILED;
					nextAttemptAt = null;
				});
	}

	/** Sends a Failed message again from the start. */
	void requeue(Instant now) {
		status = DeliveryStatus.SENDING;
		attempts = 0;
		lastError = null;
		nextAttemptAt = now;
	}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/MessagingProperties.java`:

```java
package com.protectyou.workbench.messaging;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** workbench.messaging.* in application.properties. */
@ConfigurationProperties("workbench.messaging")
record MessagingProperties(boolean senderEnabled, Duration gatewayTimeout, FakeGateway fakeGateway) {

	/** FakeRepairerGateway: a random delay in [minDelay, maxDelay], and one repairer whose system is always down. */
	record FakeGateway(long failingRepairerId, Duration minDelay, Duration maxDelay) {
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/MessagingConfig.java`:

```java
package com.protectyou.workbench.messaging;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(MessagingProperties.class)
class MessagingConfig {
}
```

Add to `backend/src/main/resources/application.properties`:

```properties
# Repairer messaging (design.md section 6, ADR 0007). Repairer 4 is Speedline Motors in the sample data.
workbench.messaging.sender-enabled=true
workbench.messaging.gateway-timeout=3s
workbench.messaging.fake-gateway.failing-repairer-id=4
workbench.messaging.fake-gateway.min-delay=500ms
workbench.messaging.fake-gateway.max-delay=1500ms
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/RepairerDelivery.java`:

```java
package com.protectyou.workbench.messaging;

/** What is sent to a repairer's system. messageId lets that system recognise a message it has already received. */
public record RepairerDelivery(long messageId, long repairerId, String claimNumber, String body) {
}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/RepairerGateway.java`:

```java
package com.protectyou.workbench.messaging;

/** The way out to repairers' systems (ADR 0007). Only FakeRepairerGateway exists; a real partner API would be another. */
public interface RepairerGateway {

	/** Delivers one message, or throws (for example RepairerUnavailableException) if the repairer's system refuses it. */
	void send(RepairerDelivery delivery);
}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/RepairerUnavailableException.java`:

```java
package com.protectyou.workbench.messaging;

/** The repairer's system didn't take the message. The sender records the message and tries again later. */
public class RepairerUnavailableException extends RuntimeException {

	public RepairerUnavailableException(String message) {
		super(message);
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/FakeRepairerGateway.java`:

```java
package com.protectyou.workbench.messaging;

import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Component;

/**
 * Stands in for the repairers' systems (ADR 0007): answers after a random 0.5–1.5 s, and always fails for one
 * configured repairer, so failure and Retry can be shown live.
 */
@Component
class FakeRepairerGateway implements RepairerGateway {

	private final MessagingProperties.FakeGateway settings;

	FakeRepairerGateway(MessagingProperties properties) {
		this.settings = properties.fakeGateway();
	}

	@Override
	public void send(RepairerDelivery delivery) {
		long delayMillis = ThreadLocalRandom.current()
				.nextLong(settings.minDelay().toMillis(), settings.maxDelay().toMillis() + 1);
		try {
			Thread.sleep(delayMillis);
		}
		catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			throw new RepairerUnavailableException("Delivery was interrupted");
		}
		if (delivery.repairerId() == settings.failingRepairerId()) {
			throw new RepairerUnavailableException("Repairer system unavailable");
		}
	}
}
```

- [ ] **Step 3: The sender, its schedule, and Retry**

Create `backend/src/main/java/com/protectyou/workbench/messaging/MessageDelivery.java`:

```java
package com.protectyou.workbench.messaging;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.protectyou.workbench.claims.ClaimDirectory;

/**
 * The background sender's work (design.md section 6). Each due message is attempted in its own transaction, which
 * holds that row's lock only while its delivery runs: a second app instance skips the row instead of sending it
 * twice. A delivery that timed out may still have arrived, so delivery is at least once.
 */
@Service
public class MessageDelivery {

	static final int MESSAGES_PER_RUN = 10;

	private final MessageQueue queue;
	private final RepairerMessageRepository messages;
	private final ClaimDirectory claims;
	private final RepairerGateway gateway;
	private final TransactionTemplate transactions;
	private final Duration timeout;
	private final ExecutorService calls = Executors.newVirtualThreadPerTaskExecutor();

	MessageDelivery(MessageQueue queue, RepairerMessageRepository messages, ClaimDirectory claims,
			RepairerGateway gateway, PlatformTransactionManager transactionManager, MessagingProperties properties) {
		this.queue = queue;
		this.messages = messages;
		this.claims = claims;
		this.gateway = gateway;
		this.transactions = new TransactionTemplate(transactionManager);
		this.timeout = properties.gatewayTimeout();
	}

	/** Attempts the messages due at {@code now}, at most 10. Returns how many were attempted. */
	public int deliverDue(Instant now) {
		int attempted = 0;
		while (attempted < MESSAGES_PER_RUN && Boolean.TRUE.equals(transactions.execute(status -> deliverNext(now)))) {
			attempted++;
		}
		return attempted;
	}

	private boolean deliverNext(Instant now) {
		Optional<Long> next = queue.lockNextDue(now);
		if (next.isEmpty()) {
			return false;
		}
		RepairerMessage message = messages.findById(next.get()).orElseThrow();
		RepairerDelivery delivery = new RepairerDelivery(message.getId(), message.getRepairerId(),
				claims.get(message.getClaimId()).number(), message.getBody());
		attempt(delivery).ifPresentOrElse(
				error -> message.recordFailedAttempt(error, now),
				() -> message.markDelivered(now));
		// lockNextDue is plain SQL, which doesn't make JPA write its pending changes first; write them now.
		messages.flush();
		return true;
	}

	/** Calls the gateway, giving up after the timeout. Empty means delivered; otherwise the reason it wasn't. */
	private Optional<String> attempt(RepairerDelivery delivery) {
		Future<?> call = calls.submit(() -> gateway.send(delivery));
		try {
			call.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
			return Optional.empty();
		}
		catch (TimeoutException slow) {
			call.cancel(true);
			return Optional.of("No answer from the repairer's system within " + timeout.toMillis() + " ms");
		}
		catch (ExecutionException failed) {
			Throwable cause = failed.getCause();
			return Optional.of(Objects.requireNonNullElse(cause.getMessage(), cause.getClass().getSimpleName()));
		}
		catch (InterruptedException interrupted) {
			Thread.currentThread().interrupt();
			call.cancel(true);
			return Optional.of("Delivery was interrupted");
		}
	}

	@PreDestroy
	void stop() {
		calls.shutdownNow();
	}
}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/MessageSendingSchedule.java`:

```java
package com.protectyou.workbench.messaging;

import java.time.Clock;
import java.util.concurrent.TimeUnit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Runs the background sender every 2 s (design.md section 6). Off in tests, which call MessageDelivery directly. */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "workbench.messaging.sender-enabled", havingValue = "true")
class MessageSendingSchedule {

	private final MessageDelivery delivery;
	private final Clock clock;

	MessageSendingSchedule(MessageDelivery delivery, Clock clock) {
		this.delivery = delivery;
		this.clock = clock;
	}

	/** Two seconds after the previous run ends, so runs never overlap within one instance. */
	@Scheduled(fixedDelay = 2, timeUnit = TimeUnit.SECONDS)
	void sendDueMessages() {
		delivery.deliverDue(clock.instant());
	}
}
```

In `MessageService.java`, add `import com.protectyou.workbench.shared.error.NotFoundException;` and:

```java
	/** Sends a Failed message again from the start: attempts reset, error cleared, due at once. */
	@Transactional
	public MessageResponse retry(long messageId) {
		RepairerMessage message = messages.findById(messageId)
				.orElseThrow(() -> new NotFoundException("message", messageId));
		if (message.getStatus() != DeliveryStatus.FAILED) {
			throw new RuleViolationException("MESSAGE_NOT_FAILED", "Only a message that failed to deliver can be retried");
		}
		message.requeue(clock.instant());
		return view(message);
	}
```

In `MessageController.java`, add:

```java
	@PostMapping("/messages/{messageId}/retry")
	@ResponseStatus(HttpStatus.ACCEPTED)
	MessageResponse retryMessage(@PathVariable long messageId, CurrentAdjuster adjuster) {
		return messages.retry(messageId);
	}
```

- [ ] **Step 4: Run the tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest='RetryScheduleTest,FakeRepairerGatewayTest,MessageDeliveryTest,MessageApiTest'`

Expected: `Tests run: 19, Failures: 0, Errors: 0` (retry schedule 2, fake gateway 2, delivery 7, messages 8).

If binding fails because `MessagingProperties` isn't public, make it and `FakeGateway` public, and note it in the journal.

- [ ] **Step 5: Contract, design, full suite**

```bash
cd backend && ./mvnw -q test -Dtest=OpenApiContractTest -Dcontract.update=true
cd ../frontend && npm run gen:api && npm run build
cd ../backend && ./mvnw verify
```

Expected: backend `Tests run: 132, Failures: 0, Errors: 0`.

In `docs/design.md`:
- **Section 5, the 422 row:** replace `` `NO_REPAIRER` |`` with `` `NO_REPAIRER`, `MESSAGE_NOT_FAILED` |``.
- **Section 8, Known gaps:** add after the "Real repairer integration" row:

  ```markdown
  | Duplicate delivery after a timeout | A delivery that timed out may still have arrived, and the retry sends it again (at least once) | The repairer's system ignores a message id it has already received (the id goes with every delivery) |
  ```

- [ ] **Step 6: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add backend contract frontend/src/api/schema.ts docs/design.md JOURNAL.md
git commit -m "Deliver repairer messages in the background with retries, and allow Retry"
```

---

### Task 3: Replies from the repairer

**Files:**
- Modify: `backend/src/test/java/com/protectyou/workbench/TestData.java` (`claimNumber`)
- Create: `backend/src/test/java/com/protectyou/workbench/messaging/InboundMessageApiTest.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/shared/error/NotFoundException.java` (a constructor taking the detail)
- Modify: `backend/src/main/java/com/protectyou/workbench/claims/RepairEstimate.java` (constructor)
- Create: `backend/src/main/java/com/protectyou/workbench/claims/RepairEstimateService.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/messaging/RepairerMessage.java` (`inbound`)
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/InboundMessageRequest.java`
- Modify: `backend/src/main/java/com/protectyou/workbench/messaging/MessageService.java` (`receive`)
- Create: `backend/src/main/java/com/protectyou/workbench/messaging/RepairerIntegrationController.java`
- Modify: `contract/openapi.json`, `frontend/src/api/schema.ts` (regenerated), `docs/design.md` (error code)

**Interfaces:**
- **Consumes:** `ClaimDirectory.findByNumber` (Task 1); `CurrencyMismatchException` (slice 2).
- **Produces:**
  - `POST /api/v1/integrations/repairers/{repairerId}/messages` (operationId `receiveRepairerMessage`), returning 201 `MessageResponse`.
  - `InboundMessageRequest {claimNumber, body, revisedEstimate: {amount, currency} | null}`.
  - `RepairEstimateService.record(...)`.

- [ ] **Step 1: Write the failing tests**

In `TestData.java`, add:

```java
	public String claimNumber(long claimId) {
		return jdbc.queryForObject("select number from claim where id = ?", String.class, claimId);
	}
```

Create `backend/src/test/java/com/protectyou/workbench/messaging/InboundMessageApiTest.java`:

```java
package com.protectyou.workbench.messaging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.protectyou.workbench.IntegrationTest;
import com.protectyou.workbench.TestData;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The repairer's system calling in. It sends no X-Adjuster-Id: it isn't an adjuster. */
@IntegrationTest
class InboundMessageApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	TestData data;

	long ananya;
	long repairer;
	long claimId;
	String claimNumber;

	@BeforeEach
	void setUp() {
		ananya = data.adjuster("Ananya Test");
		repairer = data.repairer("Sharma Test Works");
		claimId = data.insert(data.claimFor(ananya).repairer(repairer)); // reserve ₹70,000
		claimNumber = data.claimNumber(claimId);
	}

	@Test
	void storesAReplyFromTheClaimsRepairer() throws Exception {
		reply(repairer, claimNumber, "Photos uploaded.", null)
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.direction").value("INBOUND"))
				.andExpect(jsonPath("$.status").value("RECEIVED"))
				.andExpect(jsonPath("$.sentBy").value(nullValue()))
				.andExpect(jsonPath("$.repairer.name").value("Sharma Test Works"));
		thread().andExpect(jsonPath("$[0].body").value("Photos uploaded."));
	}

	@Test
	void savesARevisedEstimateAndRaisesTheReserveWarning() throws Exception {
		reply(repairer, claimNumber, "Rear panel also needs replacing.", "{\"amount\": \"85000\", \"currency\": \"INR\"}")
				.andExpect(status().isCreated());

		mockMvc.perform(get("/api/v1/claims/{id}/estimates", claimId).header("X-Adjuster-Id", ananya))
				.andExpect(jsonPath("$[0].amount.amount").value("85000.00"))
				.andExpect(jsonPath("$[0].description").value("Rear panel also needs replacing."));
		mockMvc.perform(get("/api/v1/claims/{id}", claimId).header("X-Adjuster-Id", ananya))
				.andExpect(jsonPath("$.warnings[*].code").value(hasItem("ESTIMATE_EXCEEDS_RESERVE")));
	}

	@Test
	void refusesARepairerTheClaimIsNotAssignedTo() throws Exception {
		long otherRepairer = data.repairer("Coastal Test Motors");

		reply(otherRepairer, claimNumber, "Hello", null)
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("WRONG_REPAIRER"));
	}

	@Test
	void refusesAnUnknownClaimNumber() throws Exception {
		reply(repairer, "MC-NOPE", "Hello", null)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No claim with number MC-NOPE"));
	}

	@Test
	void refusesAnUnknownRepairer() throws Exception {
		reply(999999, claimNumber, "Hello", null)
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("No repairer with id 999999"));
	}

	@Test
	void refusesAnEstimateInAnotherCurrencyAndStoresNothing() throws Exception {
		reply(repairer, claimNumber, "Revised estimate.", "{\"amount\": \"85000\", \"currency\": \"SGD\"}")
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CURRENCY_MISMATCH"));
		thread().andExpect(jsonPath("$.length()").value(0));
	}

	private ResultActions reply(long fromRepairer, String number, String body, String revisedEstimate) throws Exception {
		String json = "{\"claimNumber\": \"%s\", \"body\": \"%s\", \"revisedEstimate\": %s}"
				.formatted(number, body, revisedEstimate == null ? "null" : revisedEstimate);
		return mockMvc.perform(post("/api/v1/integrations/repairers/{id}/messages", fromRepairer)
				.contentType(MediaType.APPLICATION_JSON).content(json));
	}

	private ResultActions thread() throws Exception {
		return mockMvc.perform(get("/api/v1/claims/{id}/messages", claimId).header("X-Adjuster-Id", ananya));
	}
}
```

Run: `cd backend && ./mvnw -q test -Dtest=InboundMessageApiTest`

Expected: FAIL. All 6 tests fail with 404, because no handler is mapped. The two 404 tests assert the detail text, so Spring's own 404 doesn't pass them.

- [ ] **Step 2: Saving a revised estimate (claims module)**

In `NotFoundException.java`, add:

```java
	/** For lookups by something other than an id, for example a claim number. */
	public NotFoundException(String detail) {
		super(detail);
	}
```

In `RepairEstimate.java`, add below the protected constructor:

```java
	RepairEstimate(long claimId, long repairerId, BigDecimal amount, String description, Instant receivedAt) {
		this.claimId = claimId;
		this.repairerId = repairerId;
		this.amount = amount;
		this.description = description;
		this.receivedAt = receivedAt;
	}
```

Create `backend/src/main/java/com/protectyou/workbench/claims/RepairEstimateService.java`:

```java
package com.protectyou.workbench.claims;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.shared.CurrencyMismatchException;
import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.error.NotFoundException;

/** Saves repair estimates for other modules: messaging, when a repairer's reply carries a revised estimate. */
@Service
public class RepairEstimateService {

	private final ClaimRepository claims;
	private final RepairEstimateRepository estimates;

	RepairEstimateService(ClaimRepository claims, RepairEstimateRepository estimates) {
		this.claims = claims;
		this.estimates = estimates;
	}

	/** The estimate must be in the claim's currency (ADR 0004). */
	@Transactional
	public void record(long claimId, long repairerId, Money amount, String description, Instant receivedAt) {
		Claim claim = claims.findById(claimId).orElseThrow(() -> new NotFoundException("claim", claimId));
		if (!amount.currency().equals(claim.getCurrency())) {
			throw new CurrencyMismatchException(claim.getCurrency(), amount.currency());
		}
		estimates.save(new RepairEstimate(claimId, repairerId, amount.amount(), description, receivedAt));
	}
}
```

- [ ] **Step 3: The inbound endpoint (messaging module)**

In `RepairerMessage.java`, add:

```java
	static RepairerMessage inbound(long claimId, long repairerId, String body, Instant now) {
		RepairerMessage message = new RepairerMessage();
		message.claimId = claimId;
		message.repairerId = repairerId;
		message.direction = MessageDirection.INBOUND;
		message.body = body;
		message.status = DeliveryStatus.RECEIVED;
		message.createdAt = now;
		return message;
	}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/InboundMessageRequest.java`:

```java
package com.protectyou.workbench.messaging;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.protectyou.workbench.shared.Amounts;

/** A message from a repairer's system (design.md section 5). A revised estimate becomes a new repair estimate. */
public record InboundMessageRequest(
		@NotBlank @Size(max = 40) String claimNumber,
		@NotBlank @Size(max = 2000) String body,
		@Schema(nullable = true) @Valid RevisedEstimateRequest revisedEstimate) {

	/** Must be in the claim's currency. */
	public record RevisedEstimateRequest(
			@NotBlank @Pattern(regexp = Amounts.PATTERN, message = Amounts.MESSAGE) String amount,
			@NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter currency code like INR") String currency) {
	}
}
```

In `MessageService.java`:
- Add a `RepairEstimateService estimates` field and constructor parameter.
- Add the imports `java.time.Instant`, `com.protectyou.workbench.claims.RepairEstimateService` and `com.protectyou.workbench.shared.Money`.
- Add this method:

```java
	/**
	 * Stores a reply from the claim's repairer. A revised estimate in it is saved in the same transaction, so a
	 * refused estimate stores nothing.
	 */
	@Transactional
	public MessageResponse receive(long repairerId, InboundMessageRequest request) {
		Repairer repairer = repairers.findById(repairerId).orElseThrow(() -> new NotFoundException("repairer", repairerId));
		ClaimReference claim = claims.findByNumber(request.claimNumber())
				.orElseThrow(() -> new NotFoundException("No claim with number " + request.claimNumber()));
		if (!Objects.equals(claim.repairerId(), repairerId)) {
			throw new RuleViolationException("WRONG_REPAIRER",
					repairer.getName() + " is not the repairer on claim " + claim.number());
		}
		Instant now = clock.instant();
		String body = request.body().strip();
		if (request.revisedEstimate() != null) {
			Money amount = Money.of(request.revisedEstimate().amount(), request.revisedEstimate().currency());
			estimates.record(claim.id(), repairerId, amount, body, now);
		}
		return view(messages.save(RepairerMessage.inbound(claim.id(), repairerId, body, now)));
	}
```

Create `backend/src/main/java/com/protectyou/workbench/messaging/RepairerIntegrationController.java`:

```java
package com.protectyou.workbench.messaging;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Called by a repairer's system, not by an adjuster, so it takes no X-Adjuster-Id. It has no caller
 * authentication yet (known gap, ADR 0007).
 */
@RestController
@RequestMapping("/api/v1/integrations/repairers/{repairerId}/messages")
class RepairerIntegrationController {

	private final MessageService messages;

	RepairerIntegrationController(MessageService messages) {
		this.messages = messages;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	MessageResponse receiveRepairerMessage(@PathVariable long repairerId,
			@Valid @RequestBody InboundMessageRequest request) {
		return messages.receive(repairerId, request);
	}
}
```

- [ ] **Step 4: Run the tests and confirm they pass**

Run: `cd backend && ./mvnw -q test -Dtest='InboundMessageApiTest,MessageApiTest,MessageDeliveryTest'`

Expected: `Tests run: 21, Failures: 0, Errors: 0` (inbound 6, messages 8, delivery 7).

- [ ] **Step 5: Contract, design, full suite**

```bash
cd backend && ./mvnw -q test -Dtest=OpenApiContractTest -Dcontract.update=true
cd ../frontend && npm run gen:api && npm run build
cd ../backend && ./mvnw verify
```

Expected: backend `Tests run: 138, Failures: 0, Errors: 0`.

In `docs/design.md` section 5, the 422 row: replace `` `MESSAGE_NOT_FAILED` |`` with `` `MESSAGE_NOT_FAILED`, `WRONG_REPAIRER` |``.

- [ ] **Step 6: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add backend contract frontend/src/api/schema.ts docs/design.md JOURNAL.md
git commit -m "Accept repairer replies, saving a revised estimate when one is sent"
```

---

### Task 4: Messages panel

**Files:**
- Modify: `frontend/src/api/client.ts` (`sendJson` takes extra headers)
- Modify: `frontend/src/features/claim/api.ts` (`Message`, `Repairer`, `messagePollInterval`, `useMessages`, `useSendMessage`, `useRetryMessage`)
- Modify: `frontend/src/features/claim/testFixtures.ts` (`demoMessages`)
- Create: `frontend/src/features/claim/MessagesPanel.tsx`
- Create: `frontend/src/features/claim/Messages.test.tsx`
- Modify: `frontend/src/features/claim/ClaimPage.tsx` (show the panel)
- Modify: `frontend/src/features/claim/ClaimPage.test.tsx`, `StageChange.test.tsx`, `RecordAssessment.test.tsx`, `frontend/src/features/caseload/Caseload.test.tsx` (each answers `GET …/messages`)
- Modify: `docs/plans/2026-12-16-roadmap.md` (shared names: `sendJson`)

**Interfaces:**
- **Consumes:** `GET` and `POST /claims/{id}/messages`, and `POST /messages/{id}/retry` (Tasks 1 and 2).
- **Produces:**
  - `sendJson<T>(method, path, body, headers?)`.
  - `MessagesPanel({ claim })`.
  - `messagePollInterval(messages)`.
  - The query key `['claim', claimId, 'messages']`.

- [ ] **Step 1: Write the failing tests**

In `testFixtures.ts`, add `type Message` to the import from `./api`, and add:

```ts
export const demoMessages: Message[] = [
  {
    id: 1,
    direction: 'OUTBOUND',
    body: 'Please share photos of the rear panel before starting any repairs.',
    status: 'DELIVERED',
    attempts: 1,
    lastError: null,
    sentBy: { id: 1, name: 'Ananya Rao' },
    repairer: { id: 1, name: 'Sharma Auto Works', city: 'New Delhi' },
    createdAt: '2026-12-05T04:30:00Z',
    deliveredAt: '2026-12-05T04:30:02Z',
  },
  {
    id: 2,
    direction: 'INBOUND',
    body: 'Photos uploaded. The strip-down shows the rear panel also needs replacing; revised estimate sent.',
    status: 'RECEIVED',
    attempts: 0,
    lastError: null,
    sentBy: null,
    repairer: { id: 1, name: 'Sharma Auto Works', city: 'New Delhi' },
    createdAt: '2026-12-09T08:55:00Z',
    deliveredAt: null,
  },
]
```

Create `frontend/src/features/claim/Messages.test.tsx`:

```tsx
import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { setStoredAdjusterId } from '../../shared/adjuster'
import { renderWithProviders } from '../../test/render'
import { server } from '../../test/server'
import { messagePollInterval, type Message } from './api'
import { MessagesPanel } from './MessagesPanel'
import { demoClaim, demoMessages } from './testFixtures'

const sharma = { id: 1, name: 'Sharma Auto Works', city: 'New Delhi' }

const sendingMessage: Message = {
  id: 3,
  direction: 'OUTBOUND',
  body: 'Is the car ready?',
  status: 'SENDING',
  attempts: 0,
  lastError: null,
  sentBy: { id: 1, name: 'Ananya Rao' },
  repairer: sharma,
  createdAt: '2026-12-16T05:00:00Z',
  deliveredAt: null,
}

const failedMessage: Message = { ...sendingMessage, id: 4, status: 'FAILED', attempts: 5, lastError: 'Repairer system unavailable' }

const messageBox = () => screen.findByRole('textbox', { name: 'Message to Sharma Auto Works' })

describe('MessagesPanel', () => {
  beforeEach(() => setStoredAdjusterId(1))

  it('shows who sent each message and whether it arrived', async () => {
    server.use(http.get('/api/v1/claims/12/messages', () => HttpResponse.json(demoMessages)))
    renderWithProviders(<MessagesPanel claim={demoClaim} />)

    expect(await screen.findByText('Please share photos of the rear panel before starting any repairs.')).toBeInTheDocument()
    expect(screen.getByText(/^Ananya Rao to Sharma Auto Works/)).toBeInTheDocument()
    expect(screen.getByText(/^From Sharma Auto Works/)).toBeInTheDocument()
    expect(screen.getByText('Delivered')).toBeInTheDocument()
    expect(screen.getByText('Received')).toBeInTheDocument()
  })

  it('sends the draft with an idempotency key, then clears it', async () => {
    const user = userEvent.setup()
    let thread: Message[] = []
    const posts: { key: string | null; body: unknown }[] = []
    server.use(
      http.get('/api/v1/claims/12/messages', () => HttpResponse.json(thread)),
      http.post('/api/v1/claims/12/messages', async ({ request }) => {
        posts.push({ key: request.headers.get('Idempotency-Key'), body: await request.json() })
        thread = [sendingMessage]
        return HttpResponse.json(sendingMessage, { status: 202 })
      }),
    )
    renderWithProviders(<MessagesPanel claim={demoClaim} />)

    await user.type(await messageBox(), 'Is the car ready?')
    await user.click(screen.getByRole('button', { name: 'Send' }))

    expect(await screen.findByText('Sending')).toBeInTheDocument()
    expect(posts).toEqual([{ key: expect.stringMatching(/^[0-9a-f-]{36}$/), body: { body: 'Is the car ready?' } }])
    expect(await messageBox()).toHaveValue('')
  })

  it('sends again with the same key after a failed attempt', async () => {
    const user = userEvent.setup()
    const keys: (string | null)[] = []
    server.use(
      http.get('/api/v1/claims/12/messages', () => HttpResponse.json([])),
      http.post('/api/v1/claims/12/messages', ({ request }) => {
        keys.push(request.headers.get('Idempotency-Key'))
        return keys.length === 1 ? HttpResponse.error() : HttpResponse.json(sendingMessage, { status: 202 })
      }),
    )
    renderWithProviders(<MessagesPanel claim={demoClaim} />)

    await user.type(await messageBox(), 'Is the car ready?')
    await user.click(screen.getByRole('button', { name: 'Send' }))
    expect(await screen.findByText(/send it again/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Send' }))

    await waitFor(() => expect(keys).toHaveLength(2))
    expect(keys[1]).toBe(keys[0])
  })

  it('retries a message that could not be delivered', async () => {
    const user = userEvent.setup()
    let retried = false
    server.use(
      http.get('/api/v1/claims/12/messages', () => HttpResponse.json([failedMessage])),
      http.post('/api/v1/messages/4/retry', () => {
        retried = true
        return HttpResponse.json({ ...failedMessage, status: 'SENDING', attempts: 0, lastError: null }, { status: 202 })
      }),
    )
    renderWithProviders(<MessagesPanel claim={demoClaim} />)

    expect(await screen.findByText('Not delivered after 5 attempts: Repairer system unavailable')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Retry' }))

    await waitFor(() => expect(retried).toBe(true))
  })

  it('says so when the claim has no repairer', () => {
    renderWithProviders(<MessagesPanel claim={{ ...demoClaim, repairer: null }} />)

    expect(screen.getByText('No repairer is assigned to this claim, so there is no one to message.')).toBeInTheDocument()
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
  })

  it('re-checks every 3 s only while a message is sending', () => {
    expect(messagePollInterval([...demoMessages, sendingMessage])).toBe(3000)
    expect(messagePollInterval(demoMessages)).toBe(false)
    expect(messagePollInterval(undefined)).toBe(false)
  })
})
```

Run: `cd frontend && npm test`

Expected: FAIL. `./MessagesPanel` can't be resolved, and `messagePollInterval` isn't exported.

- [ ] **Step 2: Extra headers on `sendJson`, and the message hooks**

In `client.ts`, change `sendJson` to:

```ts
/** Send a JSON body and read the JSON response. Throws ApiError for any non-2xx response. */
export async function sendJson<T>(
  method: 'POST' | 'PUT',
  path: string,
  body: unknown,
  headers: Record<string, string> = {},
): Promise<T> {
  const response = await fetch(new URL(path, window.location.origin), {
    method,
    headers: { ...requestHeaders(), 'Content-Type': 'application/json', ...headers },
    body: JSON.stringify(body),
  })
  if (!response.ok) throw new ApiError(response.status, await readProblem(response))
  return (await response.json()) as T
}
```

Add to `features/claim/api.ts`:

```ts
export type Message = components['schemas']['MessageResponse']
export type Repairer = components['schemas']['RepairerResponse']

/** Re-check every 3 s while any message is still being sent, and stop once none are (design.md section 3). */
export function messagePollInterval(messages: Message[] | undefined): number | false {
  return messages?.some((message) => message.status === 'SENDING') ? 3000 : false
}

/** The thread with the claim's repairer, oldest first. Not fetched for a claim with no repairer. */
export function useMessages(claimId: number, enabled: boolean) {
  return useQuery({
    queryKey: ['claim', claimId, 'messages'],
    queryFn: ({ signal }) => getJson<Message[]>(`/api/v1/claims/${claimId}/messages`, signal),
    refetchInterval: (query) => messagePollInterval(query.state.data),
    enabled,
  })
}

/** The key identifies the draft, so sending the same draft twice can't create two messages (design.md section 6). */
export function useSendMessage(claimId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ body, idempotencyKey }: { body: string; idempotencyKey: string }) =>
      sendJson<Message>('POST', `/api/v1/claims/${claimId}/messages`, { body }, { 'Idempotency-Key': idempotencyKey }),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['claim', claimId, 'messages'] }),
  })
}

export function useRetryMessage(claimId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (messageId: number) => sendJson<Message>('POST', `/api/v1/messages/${messageId}/retry`, {}),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['claim', claimId, 'messages'] }),
  })
}
```

- [ ] **Step 3: The panel**

Create `frontend/src/features/claim/MessagesPanel.tsx`:

```tsx
import { Alert, Badge, Button, Group, Loader, Stack, Text, Textarea } from '@mantine/core'
import { useState } from 'react'
import { formatDateTime } from '../../shared/format'
import { Panel } from '../../shared/Panel'
import { useMessages, useRetryMessage, useSendMessage, type ClaimDetail, type Message } from './api'

const statusBadge: Record<Message['status'], { label: string; color: string }> = {
  SENDING: { label: 'Sending', color: 'blue' },
  DELIVERED: { label: 'Delivered', color: 'green' },
  FAILED: { label: 'Failed', color: 'red' },
  RECEIVED: { label: 'Received', color: 'gray' },
}

/**
 * The thread with the claim's repairer. Sending only queues the message; delivery happens in the background
 * (ADR 0007), and the thread re-checks every 3 s while anything is still Sending.
 */
export function MessagesPanel({ claim }: { claim: ClaimDetail }) {
  const messages = useMessages(claim.id, claim.repairer !== null)
  const send = useSendMessage(claim.id)
  const retry = useRetryMessage(claim.id)
  const [draft, setDraft] = useState('')
  // One key per draft: sending the same text again reuses it, so a lost response can't create a duplicate.
  const [draftKey, setDraftKey] = useState(() => crypto.randomUUID())
  // A local constant, so the null check below also holds inside callbacks.
  const repairer = claim.repairer

  if (repairer === null) {
    return (
      <Panel title="Repairer messages">
        <Text size="sm" c="dimmed">
          No repairer is assigned to this claim, so there is no one to message.
        </Text>
      </Panel>
    )
  }

  const startNewDraft = (text: string) => {
    setDraft(text)
    setDraftKey(crypto.randomUUID())
  }

  return (
    <Panel title="Repairer messages">
      <Stack>
        {messages.isPending && <Loader size="sm" aria-label="Loading messages" />}
        {messages.isError && (
          <Alert color="red" variant="light" title="Couldn't load messages">
            <Button size="xs" variant="light" onClick={() => void messages.refetch()}>
              Retry
            </Button>
          </Alert>
        )}
        {messages.isSuccess && messages.data.length === 0 && (
          <Text size="sm" c="dimmed">
            No messages yet
          </Text>
        )}
        {messages.data?.map((message) => (
          <Stack key={message.id} gap={2}>
            <Group justify="space-between">
              <Text size="xs" c="dimmed">
                {message.direction === 'OUTBOUND'
                  ? `${message.sentBy?.name ?? 'Adjuster'} to ${message.repairer.name}`
                  : `From ${message.repairer.name}`}{' '}
                · {formatDateTime(message.createdAt)}
              </Text>
              <Badge size="sm" variant="light" color={statusBadge[message.status].color}>
                {statusBadge[message.status].label}
              </Badge>
            </Group>
            <Text size="sm">{message.body}</Text>
            {message.status === 'SENDING' && message.attempts > 0 && (
              <Text size="xs" c="dimmed">
                Trying again: {message.lastError}
              </Text>
            )}
            {message.status === 'FAILED' && (
              <Group gap="xs">
                <Text size="xs" c="red">
                  Not delivered after {message.attempts} attempts: {message.lastError}
                </Text>
                <Button
                  size="compact-xs"
                  variant="light"
                  loading={retry.isPending && retry.variables === message.id}
                  onClick={() => retry.mutate(message.id)}
                >
                  Retry
                </Button>
              </Group>
            )}
          </Stack>
        ))}

        <Textarea
          label={`Message to ${repairer.name}`}
          value={draft}
          onChange={(event) => startNewDraft(event.currentTarget.value)}
          autosize
          minRows={2}
        />
        {send.isError && (
          <Alert color="red" variant="light">
            {send.error.message}. Your message is kept: send it again.
          </Alert>
        )}
        <Group justify="flex-end">
          <Button
            size="xs"
            disabled={draft.trim() === ''}
            loading={send.isPending}
            onClick={() =>
              send.mutate(
                { body: draft.trim(), idempotencyKey: draftKey },
                { onSuccess: () => startNewDraft('') },
              )
            }
          >
            Send
          </Button>
        </Group>
      </Stack>
    </Panel>
  )
}
```

In `ClaimPage.tsx`, import `MessagesPanel` and put `<MessagesPanel claim={data} />` between `<AssessmentsPanel claim={data} />` and `<HistoryPanel claimId={data.id} />`.

In each of `ClaimPage.test.tsx`, `StageChange.test.tsx`, `RecordAssessment.test.tsx` and the round-trip test in `Caseload.test.tsx`, add this next to the existing `…/assessments` handler:

```ts
    http.get('/api/v1/claims/12/messages', () => HttpResponse.json([])),
```

In `docs/plans/2026-12-16-roadmap.md`, change the shared-names entry to `` `getJson<T>(path, signal?)` / `sendJson<T>(method, path, body, headers?)` ``.

- [ ] **Step 4: Run tests, build and lint**

Run: `cd frontend && npm test && npm run build && ./node_modules/.bin/oxlint`

Expected: `Tests  51 passed (51)`, `✓ built in …`, and lint exits 0 with no warnings.

- [ ] **Step 5: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add frontend docs/plans/2026-12-16-roadmap.md JOURNAL.md
git commit -m "Add the repairer messages panel with delivery status, resend safety and Retry"
```

---

### Task 5: Simulated repairer reply, and the full demo flow

**Files:**
- Modify: `frontend/src/features/claim/api.ts` (`useSimulateReply`)
- Create: `frontend/src/features/claim/ReplyDialog.tsx`
- Modify: `frontend/src/features/claim/MessagesPanel.tsx` ("Simulate repairer reply" button)
- Modify: `frontend/src/features/claim/Messages.test.tsx` (2 tests)

**Interfaces:**
- **Consumes:** `POST /api/v1/integrations/repairers/{repairerId}/messages` (Task 3).

- [ ] **Step 1: Write the failing tests**

In `Messages.test.tsx`, add the imports `import { Route, Routes } from 'react-router'`, `import { ClaimPage } from './ClaimPage'` and `demoEstimates` (from `./testFixtures`). Then add:

```tsx
const replyMessage: Message = {
  ...sendingMessage,
  id: 5,
  direction: 'INBOUND',
  body: 'Rear panel also needs replacing.',
  status: 'RECEIVED',
  sentBy: null,
}

describe('Simulate repairer reply', () => {
  beforeEach(() => setStoredAdjusterId(1))

  it('sends a reply with a revised estimate, and the new estimate appears', async () => {
    const user = userEvent.setup()
    let estimates = demoEstimates
    let reply: unknown
    server.use(
      http.get('/api/v1/claims/12', () => HttpResponse.json(demoClaim)),
      http.get('/api/v1/claims/12/estimates', () => HttpResponse.json(estimates)),
      http.get('/api/v1/claims/12/history', () => HttpResponse.json([])),
      http.get('/api/v1/claims/12/assessments', () => HttpResponse.json([])),
      http.get('/api/v1/claims/12/messages', () => HttpResponse.json([])),
      http.post('/api/v1/integrations/repairers/1/messages', async ({ request }) => {
        reply = await request.json()
        estimates = [{ ...demoEstimates[0], id: 99, amount: { amount: '95000.00', currency: 'INR' } }, ...demoEstimates]
        return HttpResponse.json(replyMessage, { status: 201 })
      }),
    )
    renderWithProviders(
      <Routes>
        <Route path="/claims/:claimId" element={<ClaimPage />} />
      </Routes>,
      { route: '/claims/12' },
    )

    await user.click(await screen.findByRole('button', { name: 'Simulate repairer reply' }))
    await user.type(screen.getByRole('textbox', { name: 'Reply' }), 'Rear panel also needs replacing.')
    await user.type(screen.getByRole('textbox', { name: 'Revised estimate in INR (optional)' }), '95000')
    await user.click(screen.getByRole('button', { name: 'Send reply' }))

    expect(await screen.findByText('₹95,000')).toBeInTheDocument()
    expect(reply).toEqual({
      claimNumber: 'MC-2026-0012',
      body: 'Rear panel also needs replacing.',
      revisedEstimate: { amount: '95000', currency: 'INR' },
    })
  })

  it('sends a reply without an estimate and closes', async () => {
    const user = userEvent.setup()
    let reply: unknown
    server.use(
      http.get('/api/v1/claims/12/messages', () => HttpResponse.json([])),
      http.post('/api/v1/integrations/repairers/1/messages', async ({ request }) => {
        reply = await request.json()
        return HttpResponse.json(replyMessage, { status: 201 })
      }),
    )
    renderWithProviders(<MessagesPanel claim={demoClaim} />)

    await user.click(await screen.findByRole('button', { name: 'Simulate repairer reply' }))
    await user.type(screen.getByRole('textbox', { name: 'Reply' }), 'Car is ready for collection.')
    await user.click(screen.getByRole('button', { name: 'Send reply' }))

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(reply).toEqual({ claimNumber: 'MC-2026-0012', body: 'Car is ready for collection.', revisedEstimate: null })
  })
})
```

Run: `cd frontend && npm test`

Expected: FAIL. There's no "Simulate repairer reply" button yet.

- [ ] **Step 2: The reply hook and dialog**

Add to `features/claim/api.ts`:

```ts
export type InboundMessageRequest = components['schemas']['InboundMessageRequest']

/**
 * For the demo: plays the repairer's own system by calling the integration endpoint it would call (ADR 0007).
 * Afterwards the whole claim reloads, because a revised estimate changes the estimates and the warnings.
 */
export function useSimulateReply(claimId: number, repairerId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (request: InboundMessageRequest) =>
      sendJson<Message>('POST', `/api/v1/integrations/repairers/${repairerId}/messages`, request),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['claim', claimId] })
      void queryClient.invalidateQueries({ queryKey: ['caseload'] })
      void queryClient.invalidateQueries({ queryKey: ['workload'] })
    },
  })
}
```

Create `frontend/src/features/claim/ReplyDialog.tsx`:

```tsx
import { Alert, Button, Group, Modal, Stack, Text, TextInput, Textarea } from '@mantine/core'
import { useState } from 'react'
import { useSimulateReply, type ClaimDetail, type Repairer } from './api'

/** Stands in for the repairer's system replying, optionally with a revised estimate (ADR 0007). */
export function ReplyDialog({ claim, repairer, onClose }: { claim: ClaimDetail; repairer: Repairer; onClose: () => void }) {
  const reply = useSimulateReply(claim.id, repairer.id)
  const [body, setBody] = useState('')
  const [estimate, setEstimate] = useState('')

  return (
    <Modal opened onClose={onClose} title={`Simulate a reply from ${repairer.name}`}>
      <Stack>
        <Text size="xs" c="dimmed">
          For the demo. This calls the integration endpoint that {repairer.name}&apos;s own system would call.
        </Text>
        <Textarea label="Reply" value={body} onChange={(event) => setBody(event.currentTarget.value)} autosize minRows={2} />
        <TextInput
          label={`Revised estimate in ${claim.currency} (optional)`}
          placeholder="95000"
          value={estimate}
          onChange={(event) => setEstimate(event.currentTarget.value)}
        />
        {reply.isError && (
          <Alert color="red" variant="light">
            {reply.error.message}
          </Alert>
        )}
        <Group justify="flex-end">
          <Button variant="default" onClick={onClose}>
            Cancel
          </Button>
          <Button
            disabled={body.trim() === ''}
            loading={reply.isPending}
            onClick={() =>
              reply.mutate(
                {
                  claimNumber: claim.number,
                  body: body.trim(),
                  revisedEstimate: estimate.trim() ? { amount: estimate.trim(), currency: claim.currency } : null,
                },
                { onSuccess: onClose },
              )
            }
          >
            Send reply
          </Button>
        </Group>
      </Stack>
    </Modal>
  )
}
```

In `MessagesPanel.tsx`:
- Import `ReplyDialog`, and add `const [replying, setReplying] = useState(false)` next to the other state.
- Replace the `<Group justify="flex-end">` that holds Send with:

```tsx
        <Group justify="space-between">
          <Button size="xs" variant="subtle" onClick={() => setReplying(true)}>
            Simulate repairer reply
          </Button>
          <Button
            size="xs"
            disabled={draft.trim() === ''}
            loading={send.isPending}
            onClick={() =>
              send.mutate(
                { body: draft.trim(), idempotencyKey: draftKey },
                { onSuccess: () => startNewDraft('') },
              )
            }
          >
            Send
          </Button>
        </Group>
        {replying && <ReplyDialog claim={claim} repairer={repairer} onClose={() => setReplying(false)} />}
```

- [ ] **Step 3: Run tests, build and lint**

Run: `cd frontend && npm test && npm run build && ./node_modules/.bin/oxlint`

Expected: `Tests  53 passed (53)`, `✓ built in …`, and lint exits 0 with no warnings.

- [ ] **Step 4: Check it against the running app**

Restart the backend with the slice 7 code. The AI then checks the real schedule and gateway with API calls, leaving MC-2026-0012 untouched for the browser demo:
- **Delivery:** send a message on one of Ananya's other claims with a working repairer. It should be Delivered within about 4 s, with no request touching the sender.
- **Failure and Retry:** retry claim 14's seeded Failed message (Speedline Motors). It should show Sending with attempts climbing, then Failed again after about 35 s.
- **A repeated send:** the same key returns the same message id.
- **A reply with a revised estimate** on the first claim: the estimate appears first in its estimates, and its warnings update.

**My browser check (the full demo flow, on MC-2026-0012):** open it from the caseload, review the incident, policy and estimates, record an assessment, approve, then:
- Send the repairer a message: Sending, then Delivered within a few seconds.
- Simulate a reply with a revised estimate of ₹95,000: the estimate appears first, and the warning reads "exceeds the reserve by ₹25,000".
- On MC-2026-0014 (Speedline Motors): Retry the failed message and watch it fail again.

- [ ] **Step 5: Journal entry, review, commit**

Add the task's journal entry, then:

```bash
git add frontend JOURNAL.md
git commit -m "Add the simulated repairer reply, completing the demo flow"
```
