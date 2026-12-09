package com.kongyun.tracememobackend;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.kongyun.tracememobackend.ai.ProjectMemoryChatService;
import com.kongyun.tracememobackend.ai.ProjectMemoryChatServiceFactory;
import com.kongyun.tracememobackend.ai.model.*;
import com.kongyun.tracememobackend.ai.tools.ProjectMemoryTools;
import com.kongyun.tracememobackend.exception.BusinessException;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import com.kongyun.tracememobackend.model.req.project.*;
import com.kongyun.tracememobackend.service.*;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.service.TokenStream;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

@SpringBootTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProjectChatIntegrationTest {
    @Autowired ProjectChatService projectChatService;
    @Autowired ProjectService projectService;
    @Autowired UserService userService;
    @Autowired FactAuditMapper factAuditMapper;
    @Autowired JdbcTemplate jdbcTemplate;
    @MockitoBean ProjectMemoryChatServiceFactory projectMemoryChatServiceFactory;

    @BeforeAll
    void schema() throws Exception {
        try (var connection = jdbcTemplate.getDataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource("sql/chat.sql"));
            try (var columns =
                    connection
                            .getMetaData()
                            .getColumns(
                                    connection.getCatalog(),
                                    null,
                                    "project_chat_session",
                                    "mode")) {
                if (!columns.next())
                    ScriptUtils.executeSqlScript(
                            connection,
                            new FileSystemResource("sql/investigation_chat_migration.sql"));
            }
            try (var columns =
                    connection
                            .getMetaData()
                            .getColumns(
                                    connection.getCatalog(),
                                    null,
                                    "project_chat_message",
                                    "toolEventsJson")) {
                if (!columns.next()) {
                    ScriptUtils.executeSqlScript(
                            connection, new FileSystemResource("sql/chat_diagnostics.sql"));
                }
            }
        }
    }

    private ProjectChatRequest question(String id, String text) {
        ProjectChatRequest request = new ProjectChatRequest();
        request.setSessionId(id);
        request.setMessage(text);
        return request;
    }

    private ProjectChatMessage awaitAnswer(String sessionId, Long userId) throws Exception {
        for (int attempt = 0; attempt < 150; attempt++) {
            var rows = projectChatService.messages(sessionId, null, userId);
            if (!rows.isEmpty()) {
                var last = rows.getLast();
                if (last.getRole() == ChatMessageRoleEnum.ASSISTANT
                        && last.getStatus() != ChatMessageStatusEnum.RUNNING) return last;
            }
            Thread.sleep(100);
        }
        fail("回答未在测试期限内完成");
        return null;
    }

    /** 模拟模型回调，但实际执行只读工具，保留数据库版本与权限验证。 */
    private void mockAnswer(Long factId, CountDownLatch started, CountDownLatch release) {
        when(projectMemoryChatServiceFactory.create(any(), any()))
                .thenAnswer(
                        invocation -> {
                            ProjectMemoryTools tools = invocation.getArgument(0);
                            ProjectMemoryChatService service = mock(ProjectMemoryChatService.class);
                            TokenStream stream = mock(TokenStream.class, RETURNS_SELF);
                            AtomicReference<Consumer<String>> partial = new AtomicReference<>();
                            AtomicReference<Consumer<ChatResponse>> complete =
                                    new AtomicReference<>();
                            AtomicReference<Consumer<Throwable>> error = new AtomicReference<>();
                            doAnswer(
                                            callback -> {
                                                partial.set(callback.getArgument(0));
                                                return stream;
                                            })
                                    .when(stream)
                                    .onPartialResponse(any());
                            doAnswer(
                                            callback -> {
                                                complete.set(callback.getArgument(0));
                                                return stream;
                                            })
                                    .when(stream)
                                    .onCompleteResponse(any());
                            doAnswer(
                                            callback -> {
                                                error.set(callback.getArgument(0));
                                                return stream;
                                            })
                                    .when(stream)
                                    .onError(any());
                            doAnswer(
                                            callback -> {
                                                try {
                                                    if (started != null) {
                                                        started.countDown();
                                                        release.await(15, TimeUnit.SECONDS);
                                                    }
                                                    tools.searchProjectFacts("", "", 1);
                                                    tools.getCurrentFacts(List.of(factId));
                                                    FactItem fact = factAuditMapper.fact(factId);
                                                    String text =
                                                            fact.getCurrentVersionId() == null
                                                                    ? "暂无已确认记录"
                                                                    : fact.getValue();
                                                    partial.get().accept(text);
                                                    complete.get()
                                                            .accept(
                                                                    ChatResponse.builder()
                                                                            .aiMessage(
                                                                                    AiMessage.from(
                                                                                            text))
                                                                            .build());
                                                } catch (Throwable failure) {
                                                    error.get().accept(failure);
                                                }
                                                return null;
                                            })
                                    .when(stream)
                                    .start();
                            when(service.answer(anyString())).thenReturn(stream);
                            return service;
                        });
    }

    @Test
    void readsCurrentVersionsAcrossSessionsAndStopsSafely() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Long userId = userService.userRegister("chat-" + suffix, "password123", "password123");
        Long outsiderId =
                userService.userRegister("chat-out-" + suffix, "password123", "password123");
        Long projectId = null;
        Long factId = null;
        CountDownLatch release = new CountDownLatch(1);
        try {
            ProjectCreateRequest create = new ProjectCreateRequest();
            create.setProjectName("问答测试项目");
            projectId = projectService.create(create, userId);
            FactItem fact = new FactItem();
            fact.setProjectId(projectId);
            fact.setSubject("样片");
            fact.setAttribute("交付日期");
            fact.setFactType(FactType.DELIVERY_DATE);
            factAuditMapper.insertFact(fact);
            factId = fact.getId();
            FactVersion version = new FactVersion();
            version.setFactId(factId);
            version.setVersion(1);
            version.setValue("12月11日");
            version.setSourceSnapshot("{\"title\":\"纪要\",\"paragraphs\":[]}");
            version.setOperatorId(userId);
            version.setReason("测试确认");
            factAuditMapper.insertVersion(version);
            fact.setCurrentVersionId(version.getId());
            fact.setVersion(1);
            factAuditMapper.activate(fact);

            mockAnswer(factId, null, null);
            var first = projectChatService.create(projectId, "交付日期", userId);
            assertThrows(
                    BusinessException.class,
                    () -> projectChatService.messages(first.getId(), null, outsiderId));
            projectChatService.send(question(first.getId(), "样片哪天交？"), userId);
            ProjectChatMessage firstAnswer = awaitAnswer(first.getId(), userId);
            assertTrue(firstAnswer.getContent().contains("12月11日"));
            assertNotNull(firstAnswer.getElapsedMillis());
            assertTrue(firstAnswer.getToolEventsJson().contains("searchProjectFacts"));
            assertTrue(firstAnswer.getToolEventsJson().contains("COMPLETED"));
            assertTrue(
                    projectChatService
                            .messages(first.getId(), null, userId)
                            .getLast()
                            .getToolEventsJson()
                            .contains("getCurrentFacts"));

            version.setId(null);
            version.setVersion(2);
            version.setValue("12月14日");
            factAuditMapper.insertVersion(version);
            fact.setCurrentVersionId(version.getId());
            fact.setVersion(2);
            factAuditMapper.activate(fact);
            var second = projectChatService.create(projectId, "新会话", userId);
            projectChatService.send(question(second.getId(), "样片什么时候交？"), userId);
            assertTrue(awaitAnswer(second.getId(), userId).getContent().contains("12月14日"));
            projectChatService.send(question(first.getId(), "现在呢？"), userId);
            assertTrue(awaitAnswer(first.getId(), userId).getContent().contains("12月14日"));

            fact.setCurrentVersionId(null);
            fact.setVersion(3);
            factAuditMapper.activate(fact);
            projectChatService.send(question(first.getId(), "再确认一次"), userId);
            ProjectChatMessage revoked = awaitAnswer(first.getId(), userId);
            assertTrue(revoked.getContent().contains("暂无已确认记录"));
            assertEquals("[]", revoked.getSourcesJson());

            CountDownLatch started = new CountDownLatch(1);
            mockAnswer(factId, started, release);
            projectChatService.send(question(first.getId(), "测试停止"), userId);
            assertTrue(started.await(10, TimeUnit.SECONDS));
            assertThrows(
                    BusinessException.class,
                    () -> projectChatService.send(question(first.getId(), "重复请求"), userId));
            projectChatService.stop(first.getId(), userId);
            assertEquals(
                    ChatMessageStatusEnum.STOPPED, awaitAnswer(first.getId(), userId).getStatus());
            release.countDown();
        } finally {
            release.countDown();
            if (projectId != null) {
                jdbcTemplate.update(
                        "DELETE FROM project_chat_session WHERE projectId=?", projectId);
                if (factId != null) {
                    jdbcTemplate.update("DELETE FROM fact_version WHERE factId=?", factId);
                    jdbcTemplate.update("DELETE FROM fact_item WHERE id=?", factId);
                }
                jdbcTemplate.update("DELETE FROM project_member WHERE projectId=?", projectId);
                jdbcTemplate.update("DELETE FROM project WHERE id=?", projectId);
            }
            jdbcTemplate.update("DELETE FROM user WHERE id IN (?,?)", userId, outsiderId);
        }
    }
}
