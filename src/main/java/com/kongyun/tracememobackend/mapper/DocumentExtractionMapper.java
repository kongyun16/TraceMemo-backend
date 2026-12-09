package com.kongyun.tracememobackend.mapper;

import com.kongyun.tracememobackend.model.entity.DocumentExtraction;

import org.apache.ibatis.annotations.*;

@Mapper
public interface DocumentExtractionMapper {
    @Select("SELECT * FROM document_extraction WHERE documentId=#{documentId}")
    DocumentExtraction find(Long documentId);

    @Insert(
            "INSERT INTO document_extraction(documentId,status,operatorId,attemptId)"
                    + " VALUES(#{documentId},'RUNNING',#{operatorId},#{attemptId})")
    int insert(
            @Param("documentId") Long documentId,
            @Param("operatorId") Long operatorId,
            @Param("attemptId") String attemptId);

    @Update(
            "UPDATE document_extraction SET"
                + " status='RUNNING',failureReason=NULL,operatorId=#{operatorId},attemptId=#{attemptId},updateTime=CURRENT_TIMESTAMP WHERE"
                + " documentId=#{documentId} AND (status='FAILED' OR (status='RUNNING' AND"
                + " updateTime < DATE_SUB(NOW(), INTERVAL 5 MINUTE)))")
    int claimRetry(
            @Param("documentId") Long documentId,
            @Param("operatorId") Long operatorId,
            @Param("attemptId") String attemptId);

    @Update(
            "UPDATE document_extraction SET"
                + " status=#{status},resultJson=#{resultJson},failureReason=#{failureReason} WHERE"
                + " documentId=#{documentId} AND attemptId=#{attemptId}")
    int complete(DocumentExtraction extraction);
}
