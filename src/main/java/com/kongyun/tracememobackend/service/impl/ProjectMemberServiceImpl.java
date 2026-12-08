package com.kongyun.tracememobackend.service.impl;

import com.kongyun.tracememobackend.exception.*;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.vo.ProjectMemberVO;
import com.kongyun.tracememobackend.service.ProjectMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ProjectMemberServiceImpl implements ProjectMemberService {
    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper projectMemberMapper;
    private final UserMapper userMapper;

    @Override
    public ProjectMember requireMember(Long projectId, Long userId) {
        ThrowUtils.throwIf(projectId == null || projectId <= 0, ErrorCode.PARAMS_ERROR);
        ProjectMember member = projectMemberMapper.find(projectId, userId);
        ThrowUtils.throwIf(member == null, ErrorCode.NO_AUTH_ERROR, "你不是该项目成员");
        return member;
    }

    @Override
    public ProjectMember requireManager(Long projectId, Long userId) {
        ProjectMember member = requireMember(projectId, userId);
        ThrowUtils.throwIf(!"manager".equals(member.getProjectRole()), ErrorCode.NO_AUTH_ERROR, "需要项目经理权限");
        return member;
    }

    @Override
    public List<ProjectMemberVO> list(Long projectId, Long userId) {
        requireMember(projectId, userId);
        return projectMemberMapper.list(projectId);
    }

    // All membership mutations lock the same project row before checking permissions.
    private Project lockActiveProject(Long projectId, Long operatorId) {
        ThrowUtils.throwIf(projectId == null || projectId <= 0, ErrorCode.PARAMS_ERROR);
        Project project = projectMapper.lockById(projectId);
        requireManager(projectId, operatorId);
        ThrowUtils.throwIf(project == null, ErrorCode.NOT_FOUND_ERROR);
        ThrowUtils.throwIf(!"active".equals(project.getStatus()), ErrorCode.OPERATION_ERROR, "归档项目不可修改");
        return project;
    }

    @Override
    @Transactional
    public void add(Long projectId, String account, Long operatorId) {
        lockActiveProject(projectId, operatorId);
        ThrowUtils.throwIf(account == null || account.isBlank() || account.length() > 256,
                ErrorCode.PARAMS_ERROR, "请输入有效账号");
        User user = userMapper.findByAccount(account.trim());
        ThrowUtils.throwIf(user == null, ErrorCode.NOT_FOUND_ERROR, "账号不存在");
        ThrowUtils.throwIf(projectMemberMapper.find(projectId, user.getId()) != null,
                ErrorCode.PARAMS_ERROR, "该用户已是项目成员");
        ProjectMember member = new ProjectMember();
        member.setProjectId(projectId);
        member.setUserId(user.getId());
        member.setProjectRole("member");
        projectMemberMapper.insert(member);
    }

    private ProjectMember getTarget(Long projectId, Long userId) {
        ThrowUtils.throwIf(userId == null || userId <= 0, ErrorCode.PARAMS_ERROR);
        ProjectMember target = projectMemberMapper.find(projectId, userId);
        ThrowUtils.throwIf(target == null, ErrorCode.NOT_FOUND_ERROR, "成员不存在");
        return target;
    }

    private void checkTargetPermission(Project project, ProjectMember target, Long operatorId) {
        ThrowUtils.throwIf(target.getUserId().equals(project.getCreatorId()), ErrorCode.NO_AUTH_ERROR,
                "不能降级或移除项目创建者");
        ThrowUtils.throwIf("manager".equals(target.getProjectRole())
                        && !operatorId.equals(project.getCreatorId()) && !operatorId.equals(target.getUserId()),
                ErrorCode.NO_AUTH_ERROR, "只有创建者可以降级或移除其他项目经理");
    }

    private void checkLastManager(ProjectMember member) {
        ThrowUtils.throwIf("manager".equals(member.getProjectRole())
                && projectMemberMapper.countManagers(member.getProjectId()) <= 1,
                ErrorCode.OPERATION_ERROR, "项目至少保留一名经理");
    }

    @Override
    @Transactional
    public void changeRole(Long projectId, Long userId, String role, Long operatorId) {
        Project project = lockActiveProject(projectId, operatorId);
        ThrowUtils.throwIf(!"manager".equals(role) && !"member".equals(role), ErrorCode.PARAMS_ERROR);
        ProjectMember target = getTarget(projectId, userId);
        if (role.equals(target.getProjectRole())) return;
        checkTargetPermission(project, target, operatorId);
        if ("member".equals(role)) checkLastManager(target);
        target.setProjectRole(role);
        projectMemberMapper.updateRole(target);
    }

    @Override
    @Transactional
    public void remove(Long projectId, Long userId, Long operatorId) {
        Project project = lockActiveProject(projectId, operatorId);
        ProjectMember target = getTarget(projectId, userId);
        checkTargetPermission(project, target, operatorId);
        checkLastManager(target);
        projectMemberMapper.delete(target.getId());
    }
}
