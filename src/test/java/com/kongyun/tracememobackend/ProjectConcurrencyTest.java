package com.kongyun.tracememobackend;

import com.kongyun.tracememobackend.exception.BusinessException;
import com.kongyun.tracememobackend.model.req.project.ProjectCreateRequest;
import com.kongyun.tracememobackend.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ProjectConcurrencyTest {
    @Autowired ProjectService projectService;
    @Autowired ProjectMemberService projectMemberService;
    @Autowired UserService userService;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired PlatformTransactionManager transactionManager;

    @org.junit.jupiter.api.BeforeEach
    void schema() throws Exception {
        try (var connection = jdbcTemplate.getDataSource().getConnection()) {
            org.springframework.jdbc.datasource.init.ScriptUtils.executeSqlScript(
                connection, new org.springframework.core.io.FileSystemResource("sql/project.sql"));
        }
    }

    @Test
    void simultaneousDemotionsKeepOneManager() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Long first = userService.userRegister("race-first-" + suffix, "password123", "password123");
        String secondAccount = "race-second-" + suffix;
        Long second = userService.userRegister(secondAccount, "password123", "password123");
        Long projectId = null;
        try (ExecutorService executorService = Executors.newFixedThreadPool(2)) {
            ProjectCreateRequest request = new ProjectCreateRequest();
            request.setProjectName("并发审核测试");
            projectId = projectService.create(request, first);
            projectMemberService.add(projectId, secondAccount, first);
            projectMemberService.changeRole(projectId, second, "manager", first);
            Long id = projectId;
            CountDownLatch start = new CountDownLatch(1);
            Future<Boolean> a = executorService.submit(() -> demote(start, id, second, first));
            Future<Boolean> b = executorService.submit(() -> demote(start, id, first, second));
            start.countDown();
            boolean resultA = a.get(15, TimeUnit.SECONDS);
            boolean resultB = b.get(15, TimeUnit.SECONDS);
            assertNotEquals(resultA, resultB);
            assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM project_member WHERE projectId=? AND projectRole='manager'",
                Long.class, id));
        } finally {
            Long id = projectId;
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                if (id != null) {
                    jdbcTemplate.update("DELETE FROM project_member WHERE projectId=?", id);
                    jdbcTemplate.update("DELETE FROM project WHERE id=?", id);
                }
                jdbcTemplate.update("DELETE FROM user WHERE id IN (?,?)", first, second);
            });
        }
    }

    private boolean demote(CountDownLatch start, Long projectId, Long target, Long operator) throws Exception {
        start.await();
        try {
            projectMemberService.changeRole(projectId, target, "member", operator);
            return true;
        } catch (BusinessException expected) {
            return false;
        }
    }
}
