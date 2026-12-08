package com.kongyun.tracememobackend.mapper;

import com.kongyun.tracememobackend.model.entity.Project;
import com.kongyun.tracememobackend.model.vo.ProjectVO;
import com.kongyun.tracememobackend.model.enums.ProjectStatusEnum;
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
}
