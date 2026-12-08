package com.kongyun.tracememobackend.controller;

import com.kongyun.tracememobackend.common.*;
import com.kongyun.tracememobackend.exception.ErrorCode;
import com.kongyun.tracememobackend.exception.ThrowUtils;
import com.kongyun.tracememobackend.model.req.project.*;
import com.kongyun.tracememobackend.model.vo.*;
import com.kongyun.tracememobackend.service.*;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@Tag(name = "project-member-controller", description = "项目成员管理")
@RestController
@RequestMapping("/project/member")
@RequiredArgsConstructor
public class ProjectMemberController {
    private final ProjectMemberService projectMemberService;
    private final com.kongyun.tracememobackend.mapper.ProjectMemberMapper projectMemberMapper;
    private final UserService userService;

    @GetMapping("/list")
    @Operation(summary = "查询项目成员")
    public BaseResponse<List<ProjectMemberVO>> listProjectMembers(@RequestParam Long projectId, HttpServletRequest request) {
        return ResultUtils.success(projectMemberService.list(projectId, userService.getLoginUser(request).getId()));
    }

    @PostMapping("/add")
    @Operation(summary = "添加已有账号为成员")
    public BaseResponse<Boolean> addProjectMember(@RequestBody ProjectMemberAddRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        projectMemberService.add(body.getProjectId(), body.getUserAccount(), userService.getLoginUser(request).getId());
        return ResultUtils.success(true);
    }

    @PostMapping("/role")
    @Operation(summary = "调整成员角色")
    public BaseResponse<Boolean> updateProjectMemberRole(@RequestBody ProjectMemberRoleRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        projectMemberService.changeRole(body.getProjectId(), body.getUserId(), body.getProjectRole(), userService.getLoginUser(request).getId());
        return ResultUtils.success(true);
    }

    @PostMapping("/remove")
    @Operation(summary = "移除项目成员")
    public BaseResponse<Boolean> removeProjectMember(@RequestBody ProjectMemberRemoveRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        projectMemberService.remove(body.getProjectId(), body.getUserId(), userService.getLoginUser(request).getId());
        return ResultUtils.success(true);
    }

    @PostMapping("/list/page")
    @Operation(summary = "分页查询")
    public BaseResponse<Page<ProjectMemberVO>> pageQuery(@RequestBody ProjectMemberQueryRequest query, HttpServletRequest request) {
        Long userId = userService.getLoginUser(request).getId();
        ThrowUtils.throwIf(query == null || query.getPageNum() < 1 || query.getPageSize() < 1
                || query.getPageSize() > 100, ErrorCode.PARAMS_ERROR);
        projectMemberService.requireMember(query.getProjectId(), userId);
        Page<ProjectMemberVO> page = new Page<>(query.getPageNum(), query.getPageSize(), projectMemberMapper.countPage(query));
        page.setRecords(projectMemberMapper.selectPage(query));
        return ResultUtils.success(page);
    }
}
