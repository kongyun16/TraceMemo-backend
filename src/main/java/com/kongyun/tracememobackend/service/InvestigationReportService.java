package com.kongyun.tracememobackend.service;

import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.req.investigation.InvestigationReportContent;

import java.util.*;

public interface InvestigationReportService {
    InvestigationReport get(String id, Long userId);

    List<InvestigationReport> list(Long projectId, String sessionId, int page, Long userId);

    List<InvestigationReportVersion> versions(String id, int page, Long userId);

    InvestigationReportVersion version(String id, int version, Long userId);

    InvestigationReport create(
            String sessionId,
            String runId,
            InvestigationReportContent content,
            Map<Long, String> readParagraphs,
            Long userId);

    InvestigationReport update(
            String id,
            int expectedRevision,
            InvestigationReportContent content,
            String runId,
            Map<Long, String> readParagraphs,
            Long userId);

    InvestigationReport saveVersion(String id, int expectedRevision, String runId, Long userId);
}
