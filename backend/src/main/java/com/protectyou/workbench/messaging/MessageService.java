package com.protectyou.workbench.messaging;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.claims.ClaimDirectory;
import com.protectyou.workbench.claims.ClaimReference;
import com.protectyou.workbench.claims.RepairEstimateService;
import com.protectyou.workbench.shared.Money;
import com.protectyou.workbench.shared.adjuster.Adjuster;
import com.protectyou.workbench.shared.adjuster.AdjusterRepository;
import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;
import com.protectyou.workbench.shared.error.NotFoundException;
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
	private final RepairEstimateService estimates;
	private final Clock clock;

	MessageService(RepairerMessageRepository messages, MessageQueue queue, ClaimDirectory claims,
			AdjusterRepository adjusters, RepairerRepository repairers, RepairEstimateService estimates, Clock clock) {
		this.messages = messages;
		this.queue = queue;
		this.claims = claims;
		this.adjusters = adjusters;
		this.repairers = repairers;
		this.estimates = estimates;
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
