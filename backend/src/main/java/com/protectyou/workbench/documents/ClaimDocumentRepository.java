package com.protectyou.workbench.documents;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

interface ClaimDocumentRepository extends JpaRepository<ClaimDocument, Long> {

	List<ClaimDocument> findByClaimIdOrderByUploadedAtDescIdDesc(Long claimId);
}
