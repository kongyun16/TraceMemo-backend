package com.kongyun.tracememobackend.mapper;

import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.vo.InvestigationCitation;
import com.kongyun.tracememobackend.model.vo.InvestigationSearchHit;

import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface InvestigationMapper {
    // 检索包含历史修订版，必须返回版本号，避免把旧版当成最新事实。
    @Select(
            """
SELECT d.id,d.projectId,d.title,d.fileType,d.status,d.revisionNumber,
       d.previousDocumentId,d.documentGroupId,d.createTime
FROM source_document d WHERE d.projectId=#{projectId} AND d.status='READY'
  AND (LOCATE(#{keyword},d.title)>0 OR EXISTS (
      SELECT 1 FROM source_paragraph p WHERE p.documentId=d.id AND LOCATE(#{keyword},p.content)>0))
ORDER BY d.id DESC LIMIT 11 OFFSET #{offset}
""")
    List<SourceDocument> searchDocuments(
            @Param("projectId") Long projectId,
            @Param("keyword") String keyword,
            @Param("offset") int offset);

    @Select(
            """
SELECT d.id AS documentId,d.title,d.revisionNumber,p.id AS paragraphId,p.paragraphNumber,
       SUBSTRING(p.content,GREATEST(1,LOCATE(#{keyword},p.content)-80),320) AS snippet
FROM source_paragraph p JOIN source_document d ON d.id=p.documentId
WHERE d.projectId=#{projectId} AND d.status='READY' AND LOCATE(#{keyword},p.content)>0
ORDER BY d.id DESC,p.paragraphNumber LIMIT 11 OFFSET #{offset}
""")
    List<InvestigationSearchHit> searchParagraphs(
            @Param("projectId") Long projectId,
            @Param("keyword") String keyword,
            @Param("offset") int offset);

    @Select(
            """
            SELECT p.* FROM source_paragraph p JOIN source_document d ON d.id=p.documentId
            WHERE d.projectId=#{projectId} AND d.id=#{documentId} AND p.paragraphNumber>=#{start}
            ORDER BY p.paragraphNumber LIMIT 6
            """)
    List<SourceParagraph> readParagraphs(
            @Param("projectId") Long projectId,
            @Param("documentId") Long documentId,
            @Param("start") int start);

    @Select(
            """
            SELECT p.id AS paragraphId,p.documentId,d.title,d.revisionNumber,p.paragraphNumber,
                   LEFT(p.content,6000) AS content,(CHAR_LENGTH(p.content)>6000) AS truncated
            FROM source_paragraph p JOIN source_document d ON d.id=p.documentId
            WHERE d.projectId=#{projectId} AND p.id=#{paragraphId}
            """)
    // 引用复核必须重新查询数据库，不能复用当前SqlSession中读到的旧原文。
    @Options(useCache = false, flushCache = Options.FlushCachePolicy.TRUE)
    InvestigationCitation citation(
            @Param("projectId") Long projectId, @Param("paragraphId") Long paragraphId);

    @Insert(
            """
INSERT INTO investigation_report
(id,projectId,sessionId,userId,title,contentJson,sourcesJson,revision,savedRevision,currentVersion)
VALUES(#{id},#{projectId},#{sessionId},#{userId},#{title},#{contentJson},#{sourcesJson},1,0,0)
""")
    int insertReport(InvestigationReport report);

    @Select("SELECT * FROM investigation_report WHERE id=#{id}")
    InvestigationReport report(String id);

    @Select("SELECT * FROM investigation_report WHERE id=#{id} FOR UPDATE")
    InvestigationReport lockReport(String id);

    @Select(
            """
SELECT id,projectId,sessionId,userId,title,revision,savedRevision,currentVersion,createTime,updateTime
FROM investigation_report WHERE projectId=#{projectId}
AND (#{sessionId} IS NULL OR sessionId=#{sessionId})
ORDER BY updateTime DESC,id DESC LIMIT 20 OFFSET #{offset}
""")
    List<InvestigationReport> reports(
            @Param("projectId") Long projectId,
            @Param("sessionId") String sessionId,
            @Param("offset") int offset);

    @Update(
            """
            UPDATE investigation_report SET title=#{title},contentJson=#{contentJson},
            sourcesJson=#{sourcesJson},revision=revision+1 WHERE id=#{id}
            """)
    int updateDraft(InvestigationReport report);

    @Insert(
            """
INSERT INTO investigation_report_version(reportId,version,title,contentJson,sourcesJson)
SELECT id,currentVersion+1,title,contentJson,sourcesJson FROM investigation_report WHERE id=#{id}
""")
    int insertVersion(String id);

    @Update(
            "UPDATE investigation_report SET savedRevision=revision,currentVersion=currentVersion+1"
                    + " WHERE id=#{id}")
    int advanceVersion(String id);

    @Select(
            """
            SELECT reportId,version,title,createTime FROM investigation_report_version
            WHERE reportId=#{id} ORDER BY version DESC LIMIT 20 OFFSET #{offset}
            """)
    List<InvestigationReportVersion> versions(@Param("id") String id, @Param("offset") int offset);

    @Select(
            "SELECT * FROM investigation_report_version WHERE reportId=#{id} AND"
                    + " version=#{version}")
    InvestigationReportVersion version(@Param("id") String id, @Param("version") int version);
}
