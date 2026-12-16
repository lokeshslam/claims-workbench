package com.protectyou.workbench.claims;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.protectyou.workbench.assessments.AssessmentService;
import com.protectyou.workbench.assessments.AssessmentView;
import com.protectyou.workbench.assessments.Exposure;
import com.protectyou.workbench.claims.ClaimDetailResponse.ClaimantResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.IncidentResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.MoneySummaryResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.PolicyResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.StageOptionResponse;
import com.protectyou.workbench.claims.ClaimDetailResponse.WarningResponse;
import com.protectyou.workbench.shared.MoneyResponse;
import com.protectyou.workbench.shared.adjuster.Adjuster;
import com.protectyou.workbench.shared.adjuster.AdjusterRepository;
import com.protectyou.workbench.shared.adjuster.AdjusterResponse;
import com.protectyou.workbench.shared.error.NotFoundException;
import com.protectyou.workbench.shared.repairer.Repairer;
import com.protectyou.workbench.shared.repairer.RepairerRepository;
import com.protectyou.workbench.shared.repairer.RepairerResponse;

/**
 * Builds the claim page's data. The rules (coverage, exposure, lifecycle) come from ClaimEvaluator,
 * which stage changes use too.
 */
@Service
@Transactional(readOnly = true)
public class ClaimQueryService {

	private final ClaimRepository claims;
	private final RepairEstimateRepository repairEstimates;
	private final StatusHistoryRepository history;
	private final ClaimEvaluator evaluator;
	private final AssessmentService assessmentService;
	private final AdjusterRepository adjusters;
	private final RepairerRepository repairers;

	ClaimQueryService(ClaimRepository claims, RepairEstimateRepository repairEstimates, StatusHistoryRepository history,
			ClaimEvaluator evaluator, AssessmentService assessmentService, AdjusterRepository adjusters,
			RepairerRepository repairers) {
		this.claims = claims;
		this.repairEstimates = repairEstimates;
		this.history = history;
		this.evaluator = evaluator;
		this.assessmentService = assessmentService;
		this.adjusters = adjusters;
		this.repairers = repairers;
	}

	public ClaimDetailResponse detail(long claimId) {
		Claim claim = find(claimId);
		ClaimEvaluation evaluation = evaluator.evaluate(claim);
		Exposure exposure = evaluation.exposure();

		return new ClaimDetailResponse(
				claim.getId(), claim.getNumber(), claim.getType(), claim.getStatus(), claim.getMarket(),
				claim.getCurrency(), claim.getVersion(), claim.getReportedAt(),
				adjuster(claim.getAssignedAdjusterId()),
				claim.getRepairerId() == null ? null : repairer(claim.getRepairerId()),
				new ClaimantResponse(claim.getClaimantName(), claim.getClaimantPhone(), claim.getClaimantEmail()),
				new IncidentResponse(claim.getIncidentDate(), claim.getIncidentLocation(), claim.getLossType(),
						claim.getIncidentDescription()),
				PolicyResponse.from(evaluation.policy()),
				new MoneySummaryResponse(MoneyResponse.of(exposure.reserve()), MoneyResponse.of(exposure.paid()),
						MoneyResponse.of(exposure.outstanding()), MoneyResponse.of(exposure.potential()),
						MoneyResponse.ofNullable(evaluation.latestEstimate()),
						MoneyResponse.ofNullable(evaluation.payable())),
				evaluation.warnings().stream().map(WarningResponse::from).toList(),
				evaluation.nextStages().stream().map(StageOptionResponse::from).toList());
	}

	public List<EstimateResponse> estimates(long claimId) {
		Claim claim = find(claimId);
		List<RepairEstimate> rows = repairEstimates.findByClaimIdOrderByReceivedAtDescIdDesc(claimId);
		Map<Long, RepairerResponse> repairersById = repairers
				.findAllById(rows.stream().map(RepairEstimate::getRepairerId).distinct().toList())
				.stream()
				.collect(Collectors.toMap(Repairer::getId, RepairerResponse::from));
		return rows.stream()
				.map(estimate -> new EstimateResponse(estimate.getId(),
						MoneyResponse.of(estimate.amountIn(claim.getCurrency())), estimate.getDescription(),
						estimate.getReceivedAt(), repairersById.get(estimate.getRepairerId())))
				.toList();
	}

	public List<StatusChangeResponse> history(long claimId) {
		find(claimId);
		List<StatusHistory> changes = history.findByClaimIdOrderByChangedAtDescIdDesc(claimId);
		Map<Long, AdjusterResponse> adjustersById = adjusters
				.findAllById(changes.stream().map(StatusHistory::getChangedBy).filter(Objects::nonNull).distinct().toList())
				.stream()
				.collect(Collectors.toMap(Adjuster::getId,
						adjuster -> new AdjusterResponse(adjuster.getId(), adjuster.getName())));
		return changes.stream()
				.map(change -> new StatusChangeResponse(change.getId(), change.getFromStatus(), change.getToStatus(),
						change.getReason(),
						change.getChangedBy() == null ? null : adjustersById.get(change.getChangedBy()),
						change.getChangedAt()))
				.toList();
	}

	public List<AssessmentResponse> assessments(long claimId) {
		Claim claim = find(claimId);
		List<AssessmentView> views = assessmentService.list(claimId, claim.getCurrency());
		Map<Long, AdjusterResponse> adjustersById = adjusters
				.findAllById(views.stream().map(AssessmentView::createdBy).distinct().toList())
				.stream()
				.collect(Collectors.toMap(Adjuster::getId,
						adjuster -> new AdjusterResponse(adjuster.getId(), adjuster.getName())));
		return views.stream()
				.map(view -> new AssessmentResponse(view.id(), view.liability(), view.liabilityPercent(),
						MoneyResponse.of(view.approvedAmount()), MoneyResponse.of(view.reserveAmount()),
						view.reserveReason(), view.acknowledgedWarnings(), view.notes(),
						adjustersById.get(view.createdBy()), view.createdAt()))
				.toList();
	}

	private Claim find(long claimId) {
		return claims.findById(claimId).orElseThrow(() -> new NotFoundException("claim", claimId));
	}

	private AdjusterResponse adjuster(long adjusterId) {
		return adjusters.findById(adjusterId)
				.map(adjuster -> new AdjusterResponse(adjuster.getId(), adjuster.getName()))
				.orElseThrow(() -> new IllegalStateException("Claim refers to missing adjuster " + adjusterId));
	}

	private RepairerResponse repairer(long repairerId) {
		return repairers.findById(repairerId)
				.map(RepairerResponse::from)
				.orElseThrow(() -> new IllegalStateException("Claim refers to missing repairer " + repairerId));
	}
}
