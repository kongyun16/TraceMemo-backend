package com.kongyun.tracememobackend.ai.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kongyun.tracememobackend.exception.*;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.FactAlias;
import com.kongyun.tracememobackend.model.entity.FactItem;
import com.kongyun.tracememobackend.model.enums.ToolCallStatusEnum;
import com.kongyun.tracememobackend.model.vo.ToolCallTrace;
import com.kongyun.tracememobackend.service.ProjectMemberService;

import dev.langchain4j.agent.tool.*;

import java.util.*;
import java.util.function.Consumer;

/** 每轮独立的只读工具，项目和成员身份由服务端绑定。 */
public class ProjectMemoryTools {
    private final Long projectId;
    private final Long userId;
    private final String sessionId;
    private final String runId;
    private final FactAuditMapper factAuditMapper;
    private final ProjectChatMapper projectChatMapper;
    private final ProjectMemberService projectMemberService;
    private final Consumer<String> progress;
    private final Map<Long, FactItem> accessed = new LinkedHashMap<>();
    private int calls;
    private final List<ToolCallTrace> traces = new ArrayList<>();
    private Consumer<ToolCallTrace> traceConsumer = trace -> {};
    private final ObjectMapper traceMapper = new ObjectMapper();

    public void onTrace(Consumer<ToolCallTrace> consumer) {
        this.traceConsumer = consumer;
    }

    public List<ToolCallTrace> traces() {
        return new ArrayList<>(traces);
    }

    protected void startTrace(String name, String label, Object arguments) {
        ToolCallTrace trace = new ToolCallTrace();
        trace.setSequence(traces.size() + 1);
        trace.setName(name);
        trace.setLabel(label);
        trace.setArguments(arguments);
        trace.setStatus(ToolCallStatusEnum.RUNNING);
        trace.setStartedNanos(System.nanoTime());
        traces.add(trace);
        traceConsumer.accept(trace);
    }

    protected Object finishTrace(Object result) {
        ToolCallTrace trace = traces.getLast();
        trace.setElapsedMillis((System.nanoTime() - trace.getStartedNanos()) / 1_000_000);
        trace.setStatus(ToolCallStatusEnum.COMPLETED);
        try {
            String json = traceMapper.writeValueAsString(result);
            trace.setResult(json.length() > 12000 ? json.substring(0, 12000) + "（结果截断）" : json);
        } catch (Exception exception) {
            trace.setResult("结果序列化失败");
        }
        traceConsumer.accept(trace);
        return result;
    }

    public void recordFailure() {
        if (traces.isEmpty() || traces.getLast().getStatus() != ToolCallStatusEnum.RUNNING) return;
        ToolCallTrace trace = traces.getLast();
        trace.setStatus(ToolCallStatusEnum.FAILED);
        trace.setElapsedMillis((System.nanoTime() - trace.getStartedNanos()) / 1_000_000);
        trace.setResult("工具调用失败或本轮回答已停止");
        try {
            traceConsumer.accept(trace);
        } catch (RuntimeException ignored) {
            /* 连接关闭后保留记录。 */
        }
    }

    public ProjectMemoryTools(
            Long projectId,
            Long userId,
            String sessionId,
            String runId,
            FactAuditMapper factAuditMapper,
            ProjectChatMapper projectChatMapper,
            ProjectMemberService projectMemberService,
            Consumer<String> progress) {
        this.projectId = projectId;
        this.userId = userId;
        this.sessionId = sessionId;
        this.runId = runId;
        this.factAuditMapper = factAuditMapper;
        this.projectChatMapper = projectChatMapper;
        this.projectMemberService = projectMemberService;
        this.progress = progress;
    }

    protected void beforeCall(String description) {
        projectMemberService.requireMember(projectId, userId);
        var session = projectChatMapper.session(sessionId);
        ThrowUtils.throwIf(
                session == null || !runId.equals(session.getActiveRun()),
                ErrorCode.OPERATION_ERROR,
                "本轮回答已停止");
        ThrowUtils.throwIf(++calls > callLimit(), ErrorCode.OPERATION_ERROR, "本轮查询次数达到上限");
        progress.accept(description);
    }

    protected int callLimit() {
        return 10;
    }

    @Tool("搜索当前项目的事实目录。可用短关键词和事实类型筛选，空关键词列出事项。返回的是目录及生效状态，需要继续读取当前值。")
    public Object searchProjectFacts(
            @P("对象或属性关键词，可为空。一次用一个短词，如部署；没有匹配时尝试交付、上线等表达") String keyword,
            @P("RESPONSIBLE_PERSON、DELIVERY_DATE、CUSTOMER_PREFERENCE，或空字符串表示全部") String factType,
            @P("页码，从1开始，每页20项") int page) {
        beforeCall("正在搜索项目事项");
        startTrace(
                "searchProjectFacts",
                "搜索项目事项",
                Map.of(
                        "keyword",
                        keyword == null ? "" : keyword,
                        "factType",
                        factType == null ? "" : factType,
                        "page",
                        page));
        String query = keyword == null ? "" : keyword.strip().toLowerCase(Locale.ROOT);
        ThrowUtils.throwIf(page < 1 || page > 1000 || query.length() > 100, ErrorCode.PARAMS_ERROR);
        var aliases = factAuditMapper.aliases(projectId);
        var matches =
                factAuditMapper.facts(projectId).stream()
                        .filter(
                                fact ->
                                        factType == null
                                                || factType.isBlank()
                                                || fact.getFactType().name().equals(factType))
                        .filter(fact -> matchesName(fact, query, aliases))
                        .toList();
        return finishTrace(
                Map.of(
                        "total",
                        matches.size(),
                        "page",
                        page,
                        "items",
                        matches.stream()
                                .skip((long) (page - 1) * 20)
                                .limit(20)
                                .map(
                                        fact ->
                                                Map.of(
                                                        "factId",
                                                        fact.getId(),
                                                        "subject",
                                                        fact.getSubject(),
                                                        "attribute",
                                                        fact.getAttribute(),
                                                        "factType",
                                                        fact.getFactType(),
                                                        "effective",
                                                        fact.getCurrentVersionId() != null,
                                                        "aliases",
                                                        aliases.stream()
                                                                .filter(
                                                                        alias ->
                                                                                alias.getFactId()
                                                                                        .equals(
                                                                                                fact
                                                                                                        .getId()))
                                                                .map(
                                                                        alias ->
                                                                                alias.getSubject()
                                                                                        + "／"
                                                                                        + alias
                                                                                                .getAttribute())
                                                                .toList()))
                                .toList()));
    }

    /** 同时搜索规范名称和人工确认的别名，始终返回同一个事实ID。 */
    private boolean matchesName(FactItem fact, String query, List<FactAlias> aliases) {
        String name = fact.getSubject() + " " + fact.getAttribute();
        if (name.toLowerCase(Locale.ROOT).contains(query)) return true;
        for (FactAlias alias : aliases) {
            if (!alias.getFactId().equals(fact.getId())) continue;
            String aliasName = alias.getSubject() + " " + alias.getAttribute();
            if (aliasName.toLowerCase(Locale.ROOT).contains(query)) return true;
        }
        return false;
    }

    @Tool("读取事项的当前已确认值。撤销的事项返回暂无已确认记录。最多读取10项，ID必须来自当前项目搜索结果。")
    public Object getCurrentFacts(@P("事实ID列表") List<Long> factIds) {
        beforeCall("正在读取当前有效记忆");
        startTrace(
                "getCurrentFacts",
                "读取有效记忆",
                Map.of("factIds", factIds == null ? List.of() : factIds));
        ThrowUtils.throwIf(
                factIds == null || factIds.isEmpty() || factIds.size() > 10,
                ErrorCode.PARAMS_ERROR);
        List<Map<String, Object>> result = new ArrayList<>();
        int length = 0;
        for (Long id : factIds.stream().distinct().toList()) {
            FactItem fact = requireFact(id);
            length += fact.getValue() == null ? 0 : fact.getValue().length();
            ThrowUtils.throwIf(length > 12000, ErrorCode.PARAMS_ERROR, "返回内容过长，请减少一次读取的事项");
            remember(fact);
            result.add(
                    Map.of(
                            "factId",
                            id,
                            "subject",
                            fact.getSubject(),
                            "attribute",
                            fact.getAttribute(),
                            "value",
                            fact.getCurrentVersionId() == null ? "暂无已确认记录" : fact.getValue(),
                            "version",
                            fact.getVersion(),
                            "effective",
                            fact.getCurrentVersionId() != null));
        }
        return finishTrace(result);
    }

    @Tool("查看当前有效事实的原文依据。仅返回已确认版本的来源，不读取未审核资料。")
    public Object getFactEvidence(@P("事实ID") Long factId) {
        beforeCall("正在核对原文依据");
        startTrace("getFactEvidence", "核对原文依据", Map.of("factId", factId == null ? 0 : factId));
        FactItem fact = requireFact(factId);
        remember(fact);
        String source = fact.getSourceSnapshot() == null ? "暂无已确认依据" : fact.getSourceSnapshot();
        boolean truncated = source.length() > 12000;
        return finishTrace(
                Map.of(
                        "factId",
                        factId,
                        "effective",
                        fact.getCurrentVersionId() != null,
                        "source",
                        truncated ? source.substring(0, 12000) : source,
                        "truncated",
                        truncated));
    }

    private void remember(FactItem fact) {
        FactItem previous = accessed.get(fact.getId());
        ThrowUtils.throwIf(
                previous != null && previous.getVersion() != fact.getVersion(),
                ErrorCode.OPERATION_ERROR,
                "查询期间记忆已变化，请重试");
        accessed.put(fact.getId(), fact);
    }

    private FactItem requireFact(Long id) {
        FactItem fact = factAuditMapper.fact(id);
        ThrowUtils.throwIf(
                fact == null || !projectId.equals(fact.getProjectId()),
                ErrorCode.NO_AUTH_ERROR,
                "事项不属于当前项目或不可访问");
        return fact;
    }

    /** 在持有项目锁时复核工具读取的版本，避免提交已过期的答案。 */
    public List<FactItem> verifiedSources() {
        projectMemberService.requireMember(projectId, userId);
        // 招呼、能力介绍和澄清问题无需查事实，允许空来源正常完成。
        List<FactItem> sources = new ArrayList<>();
        for (FactItem previous : accessed.values()) {
            FactItem current = requireFact(previous.getId());
            ThrowUtils.throwIf(
                    current.getVersion() != previous.getVersion()
                            || !Objects.equals(
                                    current.getCurrentVersionId(), previous.getCurrentVersionId()),
                    ErrorCode.OPERATION_ERROR,
                    "回答期间项目记忆已更新，请重新提问");
            if (current.getCurrentVersionId() != null) sources.add(current);
        }
        return sources;
    }
}
