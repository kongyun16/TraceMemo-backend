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

@Tag(name = "project-controller", description = "项目管理")
@RestController
@RequestMapping("/project")
@RequiredArgsConstructor
public class ProjectController {
    private final ProjectService projectService;
    private final UserService userService;

    @PostMapping("/add")
    @Operation(summary = "创建项目并设为经理")
    public BaseResponse<Long> createProject(@RequestBody ProjectCreateRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        return ResultUtils.success(projectService.create(body, userService.getLoginUser(request).getId()));
    }

    @GetMapping("/list/my")
    @Operation(summary = "查询我参与的项目")
    public BaseResponse<List<ProjectVO>> listMyProjects(HttpServletRequest request) {
        return ResultUtils.success(projectService.listMine(userService.getLoginUser(request).getId()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询项目详情")
    public BaseResponse<ProjectVO> getProject(@RequestParam Long id, HttpServletRequest request) {
        return ResultUtils.success(projectService.get(id, userService.getLoginUser(request).getId()));
    }

    @PostMapping("/update")
    @Operation(summary = "修改项目资料")
    public BaseResponse<Boolean> updateProject(@RequestBody ProjectUpdateRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        projectService.update(body, userService.getLoginUser(request).getId());
        return ResultUtils.success(true);
    }

    @PostMapping("/archive")
    @Operation(summary = "归档项目")
    public BaseResponse<Boolean> archiveProject(@RequestBody DeleteRequest body, HttpServletRequest request) {
        ThrowUtils.throwIf(body == null, ErrorCode.PARAMS_ERROR);
        projectService.archive(body.getId(), userService.getLoginUser(request).getId());
        return ResultUtils.success(true);
    }

}
