package com.kongyun.tracememobackend.ai;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.kongyun.tracememobackend.ai.model.FactType;
import com.kongyun.tracememobackend.ai.tools.ProjectMemoryTools;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.service.ProjectMemberService;

import dev.langchain4j.model.chat.response.ChatResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.*;
import java.util.concurrent.*;

/** 使用真实模型验证工具选择及流式响应，工具数据采用独立样例。 */
@SpringBootTest
class ProjectMemoryChatServiceTest {
    @Autowired ProjectMemoryChatServiceFactory projectMemoryChatServiceFactory;

    @Test
    void answersCapabilityQuestionWithoutSearching() throws Exception {
        FactAuditMapper factAuditMapper = mock(FactAuditMapper.class);
        ProjectChatMapper projectChatMapper = mock(ProjectChatMapper.class);
        ProjectMemberService projectMemberService = mock(ProjectMemberService.class);
        var tools =
                new ProjectMemoryTools(
                        1L,
                        2L,
                        "session",
                        "run",
                        factAuditMapper,
                        projectChatMapper,
                        projectMemberService,
                        description -> {});
        CompletableFuture<ChatResponse> completion = new CompletableFuture<>();
        projectMemoryChatServiceFactory
                .create(tools, List.of())
                .answer("可以聊天吗？你可以干别的事情吗？")
                .onPartialResponse(part -> {})
                .onCompleteResponse(completion::complete)
                .onError(completion::completeExceptionally)
                .start();
        assertFalse(completion.get(120, TimeUnit.SECONDS).aiMessage().text().isBlank());
        assertTrue(tools.verifiedSources().isEmpty());
        verifyNoInteractions(factAuditMapper);
    }

    @Test
    void searchesAndReadsBeforeAnswering() throws Exception {
        FactAuditMapper factAuditMapper = mock(FactAuditMapper.class);
        ProjectChatMapper projectChatMapper = mock(ProjectChatMapper.class);
        ProjectMemberService projectMemberService = mock(ProjectMemberService.class);
        ProjectChatSession session = new ProjectChatSession();
        session.setActiveRun("run");
        when(projectChatMapper.session("session")).thenReturn(session);
        FactItem fact = new FactItem();
        fact.setId(21L);
        fact.setProjectId(1L);
        fact.setSubject("FreeCoding部署功能");
        fact.setAttribute("计划交付测试日期");
        fact.setFactType(FactType.DELIVERY_DATE);
        fact.setValue("计划于2026年12月21日交付测试");
        fact.setVersion(1);
        fact.setCurrentVersionId(31L);
        fact.setSourceSnapshot(
                "{\"title\":\"周会纪要\",\"paragraphs\":[{\"paragraphNumber\":1,\"content\":\"部署功能计划于2026年12月21日交付测试。\"}]}");
        when(factAuditMapper.facts(1L)).thenReturn(List.of(fact));
        when(factAuditMapper.fact(21L)).thenReturn(fact);
        var tools =
                new ProjectMemoryTools(
                        1L,
                        2L,
                        "session",
                        "run",
                        factAuditMapper,
                        projectChatMapper,
                        projectMemberService,
                        description -> {});
        CompletableFuture<ChatResponse> completion = new CompletableFuture<>();
        projectMemoryChatServiceFactory
                .create(tools, List.of())
                .answer("部署功能什么时候交付测试？请说明依据。")
                .onPartialResponse(part -> {})
                .onCompleteResponse(completion::complete)
                .onError(completion::completeExceptionally)
                .start();
        String answer = completion.get(120, TimeUnit.SECONDS).aiMessage().text();
        assertFalse(answer.isBlank());
        assertTrue(answer.contains("21"), answer);
        assertEquals(1, tools.verifiedSources().size());
        verify(factAuditMapper, atLeastOnce()).facts(1L);
        verify(factAuditMapper, atLeastOnce()).fact(21L);
    }
}
