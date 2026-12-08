package com.kongyun.tracememobackend.service;

import com.kongyun.tracememobackend.model.entity.ProjectMember;
import com.kongyun.tracememobackend.model.vo.ProjectMemberVO;
import java.util.List;

public interface ProjectMemberService {
    ProjectMember requireMember(Long projectId, Long userId);
    ProjectMember requireManager(Long projectId, Long userId);
    List<ProjectMemberVO> list(Long projectId, Long userId);
    void add(Long projectId, String account, Long operatorId);
    void changeRole(Long projectId, Long userId, String role, Long operatorId);
    void remove(Long projectId, Long userId, Long operatorId);
}
