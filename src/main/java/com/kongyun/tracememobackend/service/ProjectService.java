package com.kongyun.tracememobackend.service;

import com.kongyun.tracememobackend.model.req.project.*;
import com.kongyun.tracememobackend.model.vo.ProjectVO;
import java.util.List;

public interface ProjectService {
    Long create(ProjectCreateRequest request, Long userId);
    List<ProjectVO> listMine(Long userId);
    ProjectVO get(Long projectId, Long userId);
    void update(ProjectUpdateRequest request, Long userId);
    void archive(Long projectId, Long userId);
}
