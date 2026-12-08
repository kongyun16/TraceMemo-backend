package com.kongyun.tracememobackend.mapper;

import com.kongyun.tracememobackend.model.entity.ProjectMember;
import com.kongyun.tracememobackend.model.vo.ProjectMemberVO;
import com.kongyun.tracememobackend.model.req.project.ProjectMemberQueryRequest;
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

 @Select("<script>SELECT COUNT(*) FROM project_member m JOIN user u ON m.userId=u.id WHERE m.projectId=#{query.projectId}<if test=\"query.keyword != null and query.keyword != &quot;&quot;\"> AND (LOCATE(#{query.keyword},u.userAccount)>0 OR LOCATE(#{query.keyword},u.userName)>0)</if><if test=\"query.projectRole != null and query.projectRole != &quot;&quot;\"> AND m.projectRole=#{query.projectRole}</if></script>")
 long countPage(@Param("query") ProjectMemberQueryRequest query);
 @Select("<script>SELECT m.*,u.userAccount,u.userName,u.userAvatar FROM project_member m JOIN user u ON m.userId=u.id WHERE m.projectId=#{query.projectId}<if test=\"query.keyword != null and query.keyword != &quot;&quot;\"> AND (LOCATE(#{query.keyword},u.userAccount)>0 OR LOCATE(#{query.keyword},u.userName)>0)</if><if test=\"query.projectRole != null and query.projectRole != &quot;&quot;\"> AND m.projectRole=#{query.projectRole}</if> ORDER BY m.createTime,m.id LIMIT #{query.pageSize} OFFSET #{query.offset}</script>")
 List<ProjectMemberVO> selectPage(@Param("query") ProjectMemberQueryRequest query);
}
