package com.kongyun.tracememobackend.service.impl;
import com.kongyun.tracememobackend.service.*;
import com.kongyun.tracememobackend.common.Page;
import com.kongyun.tracememobackend.exception.*;
import com.kongyun.tracememobackend.mapper.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.enums.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
@Service
@RequiredArgsConstructor
public class DocumentServiceImpl implements DocumentService {
 private final DocumentMapper documentMapper;
 private final ProjectMapper projectMapper;
 private final ProjectMemberService projectMemberService;
 private final DocumentParser documentParser;
 /** 写入资料前锁定项目，与项目归档、成员权限变更保持一致。 */
 private void requireWritable(Long projectId,Long userId) {
  ThrowUtils.throwIf(projectId==null || projectId<=0,ErrorCode.PARAMS_ERROR);
  Project project=projectMapper.lockById(projectId);
  projectMemberService.requireManager(projectId,userId);
  ThrowUtils.throwIf(project==null,ErrorCode.NOT_FOUND_ERROR);
  ThrowUtils.throwIf(project.getStatus()!=ProjectStatusEnum.ACTIVE,ErrorCode.OPERATION_ERROR,"归档项目不可修改");
 }
 @Transactional
 public Long importDocument(Long projectId,String title,String fileType,byte[] content,Long userId) {
  requireWritable(projectId,userId);
  ThrowUtils.throwIf(title==null || title.isBlank() || title.length()>200,ErrorCode.PARAMS_ERROR,"资料名称应为1至200字符");
  ThrowUtils.throwIf(content==null || content.length==0 || content.length>5*1024*1024,ErrorCode.PARAMS_ERROR,"资料大小应在5MB以内");
  ThrowUtils.throwIf(!"txt".equals(fileType) && !"docx".equals(fileType),ErrorCode.PARAMS_ERROR,"仅支持TXT和DOCX");
  SourceDocument document=new SourceDocument();
  document.setProjectId(projectId); document.setTitle(title.strip()); document.setFileType(fileType);
  document.setContent(content); document.setUploaderId(userId); document.setStatus(DocumentStatusEnum.FAILED);
  documentMapper.insert(document);
  parse(document);
  return document.getId();
 }
 /** 解析失败也保留原始资料，供查看原因及重新解析。 */
 private void parse(SourceDocument document) {
  List<String> paragraphs;
  try { paragraphs=documentParser.parse(document.getContent(),document.getFileType()); }
  catch(Exception exception) {
   document.setStatus(DocumentStatusEnum.FAILED);
   document.setFailureReason("解析失败，请检查文件格式；TXT请使用UTF-8编码");
   documentMapper.updateResult(document);
   return;
  }
  documentMapper.deleteParagraphs(document.getId());
  int number=0;
  for(String content:paragraphs) {
   SourceParagraph paragraph=new SourceParagraph();
   paragraph.setDocumentId(document.getId()); paragraph.setParagraphNumber(++number); paragraph.setContent(content);
   documentMapper.insertParagraph(paragraph);
  }
  document.setStatus(DocumentStatusEnum.READY); document.setFailureReason(null); documentMapper.updateResult(document);
 }
 public Page<SourceDocument> list(Long projectId,String keyword,int pageNum,int pageSize,Long userId) {
  projectMemberService.requireMember(projectId,userId);
  ThrowUtils.throwIf(pageNum<1 || pageSize<1 || pageSize>100,ErrorCode.PARAMS_ERROR);
  String search=keyword==null?"":keyword.strip();
  Page<SourceDocument> page=new Page<>(pageNum,pageSize,documentMapper.count(projectId,search));
  page.setRecords(documentMapper.list(projectId,search,pageSize,(long)(pageNum-1)*pageSize));
  return page;
 }
 public SourceDocument get(Long id,Long userId) {
  SourceDocument document=documentMapper.findById(id);
  ThrowUtils.throwIf(document==null,ErrorCode.NOT_FOUND_ERROR);
  projectMemberService.requireMember(document.getProjectId(),userId);
  return document;
 }
 public List<SourceParagraph> paragraphs(Long id,Long userId) {
  get(id,userId);
  return documentMapper.paragraphs(id);
 }
 @Transactional
 public void retry(Long id,Long userId) {
  SourceDocument summary=get(id,userId);
  requireWritable(summary.getProjectId(),userId);
  SourceDocument document=documentMapper.lockById(id);
  ThrowUtils.throwIf(document==null,ErrorCode.NOT_FOUND_ERROR);
  parse(document);
 }
 @Transactional
 public void delete(Long id,Long userId) {
  SourceDocument document=get(id,userId);
  requireWritable(document.getProjectId(),userId);
  documentMapper.delete(id);
 }
}
