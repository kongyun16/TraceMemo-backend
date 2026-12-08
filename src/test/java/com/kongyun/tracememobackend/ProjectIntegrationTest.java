package com.kongyun.tracememobackend;

import com.kongyun.tracememobackend.exception.BusinessException;
import com.kongyun.tracememobackend.model.req.project.*;
import com.kongyun.tracememobackend.model.enums.ProjectStatusEnum;
import com.kongyun.tracememobackend.service.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.core.io.FileSystemResource;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@Transactional
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProjectIntegrationTest {
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired org.springframework.test.web.servlet.MockMvc mockMvc;
    @Autowired ProjectService projectService;
    @Autowired ProjectMemberService projectMemberService;
    @Autowired UserService userService;
    Long manager;
    Long member;
    String memberAccount;

    @BeforeAll
    void schema() throws Exception {
        try (var connection = jdbcTemplate.getDataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource("sql/project.sql"));
        }
    }

    @BeforeEach
    void accounts() {
        String suffix = UUID.randomUUID().toString();
        manager = userService.userRegister("manager-" + suffix, "testPassword123", "testPassword123");
        memberAccount = "member-" + suffix;
        member = userService.userRegister(memberAccount, "testPassword123", "testPassword123");
    }

    Long create() {
        ProjectCreateRequest request = new ProjectCreateRequest();
        request.setProjectName("集成测试项目");
        request.setDescription("测试结束回滚");
        return projectService.create(request, manager);
    }

    @Test
    void creatorBecomesManagerAndOutsiderIsDenied() {
        Long id = create();
        assertEquals("manager", projectService.get(id, manager).getProjectRole());
        assertThrows(BusinessException.class, () -> projectService.get(id, member));
        assertEquals(1, projectService.listMine(manager).size());
        assertTrue(projectService.listMine(member).isEmpty());
    }

    @Test
    void removalImmediatelyRevokesAccessAndDuplicateAddFails() {
        Long id = create();
        projectMemberService.add(id, memberAccount, manager);
        assertEquals("member", projectService.get(id, member).getProjectRole());
        assertThrows(BusinessException.class, () -> projectMemberService.add(id, memberAccount, manager));
        assertThrows(BusinessException.class, () -> projectMemberService.add(id, memberAccount, member));
        projectMemberService.remove(id, member, manager);
        assertThrows(BusinessException.class, () -> projectMemberService.list(id, member));
        projectMemberService.add(id, memberAccount, manager);
        assertEquals(2, projectMemberService.list(id, manager).size());
    }

    @Test
    void lastManagerCannotBeRemovedOrDemoted() {
        Long id = create();
        assertThrows(BusinessException.class, () -> projectMemberService.remove(id, manager, manager));
        assertThrows(BusinessException.class, () -> projectMemberService.changeRole(id, manager, "member", manager));
        projectMemberService.add(id, memberAccount, manager);
        projectMemberService.changeRole(id, member, "manager", manager);
        assertThrows(BusinessException.class, () -> projectMemberService.changeRole(id, manager, "member", member));
        assertThrows(BusinessException.class, () -> projectMemberService.remove(id, manager, member));
        assertEquals("manager", projectService.get(id, manager).getProjectRole());
        projectMemberService.changeRole(id, member, "member", manager);
        projectMemberService.remove(id, member, manager);
    }

    @Test
    void archiveRetainsReadAccessAndRejectsEdits() {
        Long id = create();
        ProjectUpdateRequest update = new ProjectUpdateRequest();
        update.setId(id);
        update.setProjectName("修改后的项目");
        update.setDescription("新的简介");
        projectService.update(update, manager);
        assertEquals("修改后的项目", projectService.get(id, manager).getProjectName());
        projectService.archive(id, manager);
        assertEquals(ProjectStatusEnum.ARCHIVED, projectService.get(id, manager).getStatus());
        assertThrows(BusinessException.class, () -> projectService.update(update, manager));
        assertThrows(BusinessException.class, () -> projectMemberService.add(id, memberAccount, manager));
    }

    @Test
    void invalidCreationDoesNotWriteProject() {
        Long before = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM project", Long.class);
        ProjectCreateRequest request = new ProjectCreateRequest();
        request.setProjectName(" ");
        assertThrows(BusinessException.class, () -> projectService.create(request, manager));
        assertEquals(before, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM project", Long.class));
    }

    @Test
    void httpEndpointsEnforceSessionAndProjectMembership() throws Exception {
        Long id = create();
        var ownerSession = new org.springframework.mock.web.MockHttpSession();
        ownerSession.setAttribute("user_login", userService.getById(manager));
        var outsiderSession = new org.springframework.mock.web.MockHttpSession();
        outsiderSession.setAttribute("user_login", userService.getById(member));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/project/get").param("id", id.toString()))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value(40100));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/project/get").param("id", id.toString()).session(outsiderSession))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value(40101));
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/project/get").param("id", id.toString()).session(ownerSession))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.projectRole").value("manager"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.status").value("active"));

        projectMemberService.add(id, memberAccount, manager);
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/project/archive").session(outsiderSession)
                .contentType("application/json").content("{\"id\":" + id + "}"))
            .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value(40101));
    }
}
