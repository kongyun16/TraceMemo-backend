package com.kongyun.tracememobackend.mapper;

import com.kongyun.tracememobackend.model.entity.*;

import org.apache.ibatis.annotations.*;

import java.util.List;

/** 资料、原文段落及COS清理任务的数据访问。 */
@Mapper
public interface DocumentMapper {
    @Insert(
            "INSERT INTO source_document(projectId,title,fileType,objectKey,uploaderId,status)"
                + " VALUES(#{projectId},#{title},#{fileType},#{objectKey},#{uploaderId},#{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(SourceDocument document);

    @Select("SELECT * FROM source_document WHERE id=#{id} FOR UPDATE")
    SourceDocument lockById(Long id);

    @Select(
            "SELECT id,projectId,title,fileType,uploaderId,status,failureReason,createTime FROM"
                + " source_document WHERE projectId=#{projectId} AND LOCATE(#{keyword},title)>0"
                + " ORDER BY id DESC LIMIT #{pageSize} OFFSET #{offset}")
    List<SourceDocument> list(
            @Param("projectId") Long projectId,
            @Param("keyword") String keyword,
            @Param("pageSize") int pageSize,
            @Param("offset") long offset);

    @Select(
            "SELECT COUNT(*) FROM source_document WHERE projectId=#{projectId} AND"
                + " LOCATE(#{keyword},title)>0")
    long count(@Param("projectId") Long projectId, @Param("keyword") String keyword);

    @Select(
            "SELECT id,projectId,title,fileType,uploaderId,status,failureReason,createTime FROM"
                + " source_document WHERE id=#{id}")
    SourceDocument findById(Long id);

    @Update(
            "UPDATE source_document SET status=#{status},failureReason=#{failureReason} WHERE"
                + " id=#{id}")
    int updateResult(SourceDocument document);

    @Delete("DELETE FROM source_document WHERE id=#{id}")
    int delete(Long id);

    @Select(
            "SELECT * FROM source_paragraph WHERE documentId=#{documentId} ORDER BY"
                + " paragraphNumber")
    List<SourceParagraph> paragraphs(Long documentId);

    @Delete("DELETE FROM source_paragraph WHERE documentId=#{documentId}")
    int deleteParagraphs(Long documentId);

    @Insert(
            "INSERT INTO source_paragraph(documentId,paragraphNumber,content)"
                + " VALUES(#{documentId},#{paragraphNumber},#{content})")
    int insertParagraph(SourceParagraph paragraph);

    @Insert("INSERT INTO document_object_cleanup(objectKey) VALUES(#{objectKey})")
    int enqueueCleanup(String objectKey);

    @Select("SELECT objectKey FROM document_object_cleanup ORDER BY id LIMIT 50")
    List<String> pendingCleanup();

    @Delete("DELETE FROM document_object_cleanup WHERE objectKey=#{objectKey}")
    int completeCleanup(String objectKey);
}
