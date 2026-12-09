package com.kongyun.tracememobackend.service;

import com.kongyun.tracememobackend.ai.model.ReviewResult;
import com.kongyun.tracememobackend.model.entity.SourceParagraph;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 模型输出只有经过字段及逐字引用校验后才可保存。 */
@Component
public class FactCandidateValidator {
    public void validate(ReviewResult result, List<SourceParagraph> paragraphs) {
        if (result == null
                || result.getCandidates() == null
                || result.getWarnings() == null
                || result.getCandidates().size() > 50) {
            throw new IllegalArgumentException("模型输出结构不完整");
        }
        Map<Long, String> sources =
                paragraphs.stream()
                        .collect(
                                Collectors.toMap(
                                        SourceParagraph::getId, SourceParagraph::getContent));
        for (var candidate : result.getCandidates()) {
            if (candidate == null
                    || candidate.getFactType() == null
                    || empty(candidate.getSubject())
                    || empty(candidate.getAttribute())
                    || empty(candidate.getValue())
                    || candidate.getNature() == null
                    || candidate.getEvidence() == null
                    || candidate.getEvidence().isEmpty()) {
                throw new IllegalArgumentException("候选事实缺少必要字段");
            }
            for (var evidence : candidate.getEvidence()) {
                if (evidence == null
                        || evidence.getParagraphId() == null
                        || empty(evidence.getQuote())) {
                    throw new IllegalArgumentException("缺少原文引用");
                }
                String source = sources.get(evidence.getParagraphId());
                if (source == null || !source.contains(evidence.getQuote())) {
                    throw new IllegalArgumentException("候选引用与资料原文不一致");
                }
            }
        }
    }

    private boolean empty(String value) {
        return value == null || value.isBlank();
    }
}
