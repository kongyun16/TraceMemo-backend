package com.kongyun.tracememobackend.service;

import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.req.project.FactReviewRequest;

import java.util.List;

public interface FactAuditService {
    List<com.kongyun.tracememobackend.model.vo.FactMatchVO> matches(Long candidateId, Long userId);

    List<AuditCandidate> candidates(Long documentId, Long userId);

    List<FactItem> facts(Long projectId, Long userId);

    List<FactVersion> versions(Long factId, Long userId);

    List<ReviewRecord> reviews(Long factId, Long userId);

    void review(FactReviewRequest request, Long userId);
}
