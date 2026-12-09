package com.kongyun.tracememobackend.mapper;

import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.ChatModeEnum;

import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface ProjectChatMapper {
    @Insert(
            "INSERT INTO project_chat_session(id,projectId,userId,title,mode)"
                    + " VALUES(#{id},#{projectId},#{userId},#{title},#{mode})")
    int insertSession(ProjectChatSession session);

    @Select("SELECT * FROM project_chat_session WHERE id=#{id}")
    ProjectChatSession session(String id);

    @Select("SELECT * FROM project_chat_session WHERE id=#{id} FOR UPDATE")
    ProjectChatSession lockSession(String id);

    @Select(
            "SELECT s.* FROM project_chat_session s JOIN project_member m ON"
                + " m.projectId=s.projectId AND m.userId=#{userId} WHERE s.userId=#{userId} AND"
                + " s.mode=#{mode} AND (#{projectId} IS NULL OR s.projectId=#{projectId}) ORDER BY"
                + " s.updateTime DESC,s.id LIMIT 50")
    List<ProjectChatSession> sessions(
            @Param("userId") Long userId,
            @Param("projectId") Long projectId,
            @Param("mode") ChatModeEnum mode);

    @Update(
            "UPDATE project_chat_session SET activeRun=#{runId},runningSince=NOW(),updateTime=NOW()"
                    + " WHERE id=#{id}")
    int claim(@Param("id") String id, @Param("runId") String runId);

    @Update(
            "UPDATE project_chat_session SET activeRun=NULL,runningSince=NULL,updateTime=NOW()"
                    + " WHERE id=#{id} AND activeRun=#{runId}")
    int release(@Param("id") String id, @Param("runId") String runId);

    @Insert(
            "INSERT INTO project_chat_message(sessionId,runId,role,content,status,sourcesJson)"
                    + " VALUES(#{sessionId},#{runId},#{role},#{content},#{status},#{sourcesJson})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertMessage(ProjectChatMessage message);

    @Select(
            "SELECT * FROM project_chat_message WHERE sessionId=#{sessionId} AND (#{beforeId} IS"
                    + " NULL OR id < #{beforeId}) ORDER BY id DESC LIMIT 50")
    List<ProjectChatMessage> messages(
            @Param("sessionId") String sessionId, @Param("beforeId") Long beforeId);

    @Select(
            "SELECT m.* FROM project_chat_message m JOIN project_chat_message a ON a.runId=m.runId"
                + " AND a.role='ASSISTANT' AND a.status='COMPLETED' WHERE m.sessionId=#{id} ORDER"
                + " BY m.id DESC LIMIT 20")
    List<ProjectChatMessage> history(String id);

    @Update(
            "UPDATE project_chat_message SET"
                + " content=#{content},status=#{status},sourcesJson=#{sourcesJson},toolEventsJson=#{toolEventsJson},elapsedMillis=#{elapsedMillis},inputTokens=#{inputTokens},outputTokens=#{outputTokens}"
                + " WHERE sessionId=#{sessionId} AND runId=#{runId} AND role='ASSISTANT' AND"
                + " status='RUNNING'")
    int complete(ProjectChatMessage message);

    @Update(
            """
            UPDATE project_chat_message
            SET toolEventsJson=#{toolEventsJson},elapsedMillis=#{elapsedMillis}
            WHERE sessionId=#{sessionId} AND runId=#{runId} AND role='ASSISTANT'
            """)
    int saveDiagnostics(ProjectChatMessage message);
}
