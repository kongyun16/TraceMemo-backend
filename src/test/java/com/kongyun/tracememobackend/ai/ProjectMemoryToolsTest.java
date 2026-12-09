package com.kongyun.tracememobackend.ai;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.kongyun.tracememobackend.ai.model.FactType;
import com.kongyun.tracememobackend.ai.tools.ProjectMemoryTools;
import com.kongyun.tracememobackend.exception.BusinessException;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.service.ProjectMemberService;

import org.junit.jupiter.api.Test;

import java.util.*;

/** 直接验证工具边界，模型无法通过参数修改项目或读取外部事实。 */
class ProjectMemoryToolsTest {
    @Test
    void blocksOtherProjectsAndDetectsChangedVersions() {
        FactAuditMapper factAuditMapper = mock(FactAuditMapper.class);
        ProjectChatMapper projectChatMapper = mock(ProjectChatMapper.class);
        ProjectMemberService projectMemberService = mock(ProjectMemberService.class);
        ProjectChatSession session = new ProjectChatSession();
        session.setActiveRun("run");
        when(projectChatMapper.session("session")).thenReturn(session);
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
        assertTrue(tools.verifiedSources().isEmpty(), "非事实交流允许没有工具来源");
        verifyNoInteractions(factAuditMapper);
        FactItem fact = new FactItem();
        fact.setId(10L);
        fact.setProjectId(1L);
        fact.setSubject("部署功能");
        fact.setAttribute("交付测试日期");
        fact.setFactType(FactType.DELIVERY_DATE);
        fact.setValue("12月21日");
        fact.setVersion(1);
        fact.setCurrentVersionId(20L);
        when(factAuditMapper.facts(1L)).thenReturn(List.of(fact));
        when(factAuditMapper.fact(10L)).thenReturn(fact);
        assertNotNull(tools.searchProjectFacts("部署", "DELIVERY_DATE", 1));
        FactAlias alias = new FactAlias();
        alias.setFactId(10L);
        alias.setSubject("发布模块");
        alias.setAttribute("排期");
        when(factAuditMapper.aliases(1L)).thenReturn(List.of(alias));
        Map<?, ?> search = (Map<?, ?>) tools.searchProjectFacts("发布", "", 1);
        assertEquals(1, search.get("total"));
        tools.getCurrentFacts(List.of(10L));
        assertEquals(1, tools.verifiedSources().size());
        FactItem changed = new FactItem();
        changed.setId(10L);
        changed.setProjectId(1L);
        changed.setVersion(2);
        when(factAuditMapper.fact(10L)).thenReturn(changed);
        assertThrows(BusinessException.class, tools::verifiedSources);
        FactItem other = new FactItem();
        other.setId(11L);
        other.setProjectId(9L);
        when(factAuditMapper.fact(11L)).thenReturn(other);
        assertThrows(BusinessException.class, () -> tools.getCurrentFacts(List.of(11L)));
        session.setActiveRun(null);
        assertThrows(BusinessException.class, () -> tools.searchProjectFacts("", "", 1));
    }
}
