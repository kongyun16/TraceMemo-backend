package com.kongyun.tracememobackend.service.impl;

import com.kongyun.tracememobackend.model.enums.ProjectStatusEnum;
import com.kongyun.tracememobackend.model.enums.ProjectMemberRoleEnum;
import cn.hutool.core.bean.BeanUtil;
import com.kongyun.tracememobackend.exception.*;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.req.project.*;
import com.kongyun.tracememobackend.model.vo.ProjectVO;
import com.kongyun.tracememobackend.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProjectServiceImpl implements ProjectService {
    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper projectMemberMapper;
    private final ProjectMemberService projectMemberService;

    private void validate(String name, String description) {
        ThrowUtils.throwIf(name == null || name.isBlank() || name.trim().length() > 100,
                ErrorCode.PARAMS_ERROR, "项目名称须为1至100个字符");
        ThrowUtils.throwIf(description != null && description.length() > 1000,
                ErrorCode.PARAMS_ERROR, "项目简介不能超过1000个字符");
    }

    @Override
    @Transactional
    public Long create(ProjectCreateRequest request, Long userId) {
        validate(request.getProjectName(), request.getDescription());
        Project project = new Project();
        project.setProjectName(request.getProjectName().trim());
        project.setDescription(request.getDescription());
        project.setCreatorId(userId);
        project.setStatus(ProjectStatusEnum.ACTIVE);
        projectMapper.insert(project);
        ProjectMember member = new ProjectMember();
        member.setProjectId(project.getId());
        member.setUserId(userId);
        member.setProjectRole(ProjectMemberRoleEnum.MANAGER.getValue());
        projectMemberMapper.insert(member);
        return project.getId();
    }

    @Override
    public List<ProjectVO> listMine(Long userId) {
        return projectMapper.findMine(userId);
    }

    @Override
    public ProjectVO get(Long projectId, Long userId) {
        ProjectMember member = projectMemberService.requireMember(projectId, userId);
        Project project = projectMapper.findById(projectId);
        ThrowUtils.throwIf(project == null, ErrorCode.NOT_FOUND_ERROR);
        ProjectVO result = BeanUtil.copyProperties(project, ProjectVO.class);
        result.setProjectRole(member.getProjectRole());
        return result;
    }

    private Project lockActive(Long projectId, Long userId) {
        ThrowUtils.throwIf(projectId == null || projectId <= 0, ErrorCode.PARAMS_ERROR);
        Project project = projectMapper.lockById(projectId);
        projectMemberService.requireManager(projectId, userId);
        ThrowUtils.throwIf(project == null, ErrorCode.NOT_FOUND_ERROR);
        return project;
    }

    @Override
    @Transactional
    public void update(ProjectUpdateRequest request, Long userId) {
        validate(request.getProjectName(), request.getDescription());
        Project project = lockActive(request.getId(), userId);
        ThrowUtils.throwIf(project.getStatus() != ProjectStatusEnum.ACTIVE, ErrorCode.OPERATION_ERROR, "归档项目不可修改");
        project.setProjectName(request.getProjectName().trim());
        project.setDescription(request.getDescription());
        projectMapper.update(project);
    }

    @Override
    @Transactional
    public void archive(Long projectId, Long userId) {
        lockActive(projectId, userId);
        projectMapper.updateStatus(projectId, ProjectStatusEnum.ARCHIVED);
    }
}
