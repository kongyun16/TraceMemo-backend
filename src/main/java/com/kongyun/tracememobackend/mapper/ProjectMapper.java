package com.kongyun.tracememobackend.mapper;

import com.kongyun.tracememobackend.model.entity.Project;
import com.kongyun.tracememobackend.model.vo.ProjectVO;
import com.kongyun.tracememobackend.model.enums.ProjectStatusEnum;
import com.kongyun.tracememobackend.model.req.project.ProjectQueryRequest;
import org.apache.ibatis.annotations.*;
import java.util.List;

@Mapper
public interface ProjectMapper {
    @Insert("INSERT INTO project(projectName,description,creatorId,status) VALUES(#{projectName},#{description},#{creatorId},#{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Project project);

    @Select("SELECT * FROM project WHERE id=#{id}")
    Project findById(Long id);

    @Select("SELECT * FROM project WHERE id=#{id} FOR UPDATE")
    Project lockById(Long id);

    @Select("SELECT p.*, m.projectRole FROM project p JOIN project_member m ON p.id=m.projectId WHERE m.userId=#{userId} ORDER BY p.updateTime DESC,p.id DESC")
    List<ProjectVO> findMine(Long userId);

    @Update("UPDATE project SET projectName=#{projectName},description=#{description} WHERE id=#{id}")
    int update(Project project);

    @Update("UPDATE project SET status=#{status} WHERE id=#{id}")
    int updateStatus(@Param("id") Long id, @Param("status") ProjectStatusEnum status);

 @Select("<script>SELECT COUNT(*) FROM project p JOIN project_member m ON p.id=m.projectId WHERE m.userId=#{userId}<if test=\"query.projectName != null and query.projectName != &quot;&quot;\"> AND LOCATE(#{query.projectName},p.projectName)>0</if><if test=\"query.status != null and query.status != &quot;&quot;\"> AND p.status=#{query.status}</if><if test=\"query.projectRole != null and query.projectRole != &quot;&quot;\"> AND m.projectRole=#{query.projectRole}</if></script>")
 long countPage(@Param("query") ProjectQueryRequest query, @Param("userId") Long userId);
 @Select("<script>SELECT p.*,m.projectRole FROM project p JOIN project_member m ON p.id=m.projectId WHERE m.userId=#{userId}<if test=\"query.projectName != null and query.projectName != &quot;&quot;\"> AND LOCATE(#{query.projectName},p.projectName)>0</if><if test=\"query.status != null and query.status != &quot;&quot;\"> AND p.status=#{query.status}</if><if test=\"query.projectRole != null and query.projectRole != &quot;&quot;\"> AND m.projectRole=#{query.projectRole}</if> ORDER BY p.updateTime DESC,p.id DESC LIMIT #{query.pageSize} OFFSET #{query.offset}</script>")
 List<ProjectVO> selectPage(@Param("query") ProjectQueryRequest query, @Param("userId") Long userId);
}
