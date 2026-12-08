package com.kongyun.tracememobackend.mapper;

import com.kongyun.tracememobackend.model.entity.ProjectMember;
import com.kongyun.tracememobackend.model.vo.ProjectMemberVO;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface ProjectMemberMapper {
    @Insert("INSERT INTO project_member(projectId,userId,projectRole) VALUES(#{projectId},#{userId},#{projectRole})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ProjectMember member);

    @Select("SELECT * FROM project_member WHERE projectId=#{projectId} AND userId=#{userId}")
    ProjectMember find(@Param("projectId") Long projectId, @Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM project_member WHERE projectId=#{projectId} AND projectRole=#{projectRole}")
    long countByRole(@Param("projectId") Long projectId, @Param("projectRole") String projectRole);

    @Select("SELECT m.*,u.userAccount,u.userName,u.userAvatar FROM project_member m JOIN user u ON m.userId=u.id WHERE m.projectId=#{projectId} ORDER BY m.createTime,m.id")
    List<ProjectMemberVO> list(Long projectId);

    @Update("UPDATE project_member SET projectRole=#{projectRole} WHERE id=#{id}")
    int updateRole(ProjectMember member);

    @Delete("DELETE FROM project_member WHERE id=#{id}")
    int delete(Long id);
}
