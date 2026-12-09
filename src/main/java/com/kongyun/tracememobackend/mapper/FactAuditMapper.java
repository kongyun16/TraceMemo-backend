package com.kongyun.tracememobackend.mapper;

import com.kongyun.tracememobackend.model.entity.*;

import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface FactAuditMapper {
    @Select(
            """
            SELECT c.*,
              CASE WHEN c.status != 'APPROVED' THEN NULL
                   WHEN f.currentVersionId IS NULL THEN 'REVOKED'
                   WHEN v.version = r.afterVersion THEN 'ACTIVE'
                   ELSE 'SUPERSEDED' END AS effectiveState
            FROM fact_candidate c
            LEFT JOIN review_record r ON r.candidateId=c.id AND r.action='APPROVE'
            LEFT JOIN fact_item f ON f.id=r.factId
            LEFT JOIN fact_version v ON v.id=f.currentVersionId
            WHERE c.documentId=#{documentId}
            ORDER BY c.candidateNumber
            """)
    List<AuditCandidate> candidates(Long documentId);

    @Select("SELECT * FROM fact_candidate WHERE id=#{id}")
    AuditCandidate candidate(Long id);

    @Insert(
            "INSERT INTO"
                + " fact_candidate(projectId,documentId,candidateNumber,subject,attribute,factType,value,nature,evidenceJson,status)"
                + " VALUES(#{projectId},#{documentId},#{candidateNumber},#{subject},#{attribute},#{factType},#{value},#{nature},#{evidenceJson},'PENDING')")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertCandidate(AuditCandidate candidate);

    @Update(
            "UPDATE fact_candidate SET"
                + " status=#{status},reviewReason=#{reviewReason},reviewerId=#{reviewerId},reviewedAt=NOW()"
                + " WHERE id=#{id} AND status='PENDING'")
    int reviewCandidate(AuditCandidate candidate);

    @Select(
            "SELECT f.*,v.value,v.sourceSnapshot FROM fact_item f LEFT JOIN fact_version v ON"
                    + " f.currentVersionId=v.id WHERE f.projectId=#{projectId} ORDER BY f.id DESC")
    List<FactItem> facts(Long projectId);

    @Select(
            "SELECT f.*,v.value,v.sourceSnapshot FROM fact_item f LEFT JOIN fact_version v ON"
                    + " f.currentVersionId=v.id WHERE f.id=#{id}")
    FactItem fact(Long id);

    @Select(
            "SELECT f.*,v.value,v.sourceSnapshot FROM fact_item f LEFT JOIN fact_version v ON"
                + " f.currentVersionId=v.id WHERE f.projectId=#{projectId} AND f.subject=#{subject}"
                + " AND f.attribute=#{attribute} AND f.factType=#{factType} FOR UPDATE")
    FactItem findFact(AuditCandidate candidate);

    @Insert(
            "INSERT INTO fact_item(projectId,subject,attribute,factType)"
                    + " VALUES(#{projectId},#{subject},#{attribute},#{factType})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertFact(FactItem fact);

    @Insert(
            "INSERT INTO fact_version(factId,version,value,sourceSnapshot,operatorId,reason)"
                + " VALUES(#{factId},#{version},#{value},#{sourceSnapshot},#{operatorId},#{reason})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertVersion(FactVersion version);

    @Update(
            "UPDATE fact_item SET currentVersionId=#{currentVersionId},version=#{version} WHERE"
                    + " id=#{id}")
    int activate(FactItem fact);

    @Insert(
            "INSERT INTO"
                + " review_record(projectId,factId,candidateId,action,beforeVersion,afterVersion,operatorId,reason)"
                + " VALUES(#{projectId},#{factId},#{candidateId},#{action},#{beforeVersion},#{afterVersion},#{operatorId},#{reason})")
    int insertReview(ReviewRecord record);

    @Select("SELECT * FROM fact_version WHERE factId=#{id} ORDER BY version DESC")
    List<FactVersion> versions(Long id);

    @Select("SELECT * FROM review_record WHERE factId=#{id} ORDER BY id DESC")
    List<ReviewRecord> reviews(Long id);

    /** 获得项目锁后进行当前读，避免MySQL可重复读快照返回旧审核状态。 */
    @Select("SELECT * FROM fact_candidate WHERE id=#{id} FOR UPDATE")
    AuditCandidate lockCandidate(Long id);

    @Select(
            "SELECT f.*,v.value,v.sourceSnapshot FROM fact_item f LEFT JOIN fact_version v ON"
                    + " f.currentVersionId=v.id WHERE f.id=#{id} FOR UPDATE")
    FactItem lockFact(Long id);

    /** 读取人工确认过的表达映射，推荐界面可直接展示既有归属。 */
    @Select(
            """
            SELECT f.*,v.value,v.sourceSnapshot
            FROM fact_alias a JOIN fact_item f ON a.factId=f.id
            LEFT JOIN fact_version v ON f.currentVersionId=v.id
            WHERE a.projectId=#{projectId} AND a.subject=#{subject}
              AND a.attribute=#{attribute} AND a.factType=#{factType}
            """)
    FactItem aliasFact(AuditCandidate candidate);

    @Select(
            """
            SELECT f.*,v.value,v.sourceSnapshot
            FROM fact_alias a JOIN fact_item f ON a.factId=f.id
            LEFT JOIN fact_version v ON f.currentVersionId=v.id
            WHERE a.projectId=#{projectId} AND a.subject=#{subject}
              AND a.attribute=#{attribute} AND a.factType=#{factType}
            FOR UPDATE
            """)
    FactItem lockAliasFact(AuditCandidate candidate);

    @Insert(
            """
            INSERT INTO fact_alias(projectId,factType,subject,attribute,factId,creatorId)
            VALUES(#{candidate.projectId},#{candidate.factType},#{candidate.subject},
                   #{candidate.attribute},#{factId},#{userId})
            """)
    int insertAlias(
            @Param("candidate") AuditCandidate candidate,
            @Param("factId") Long factId,
            @Param("userId") Long userId);

    @Select(
            "SELECT factId,subject,attribute FROM fact_alias WHERE projectId=#{projectId} ORDER BY"
                + " id")
    List<FactAlias> aliases(Long projectId);
}
