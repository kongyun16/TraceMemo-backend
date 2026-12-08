package com.kongyun.tracememobackend.controller;
import com.kongyun.tracememobackend.common.*;
import com.kongyun.tracememobackend.model.entity.*;
import com.kongyun.tracememobackend.model.req.project.DocumentTextRequest;
import com.kongyun.tracememobackend.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import jakarta.servlet.http.HttpServletRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.util.*;
@RestController
@RequestMapping("/document")
@RequiredArgsConstructor
@Tag(name="document-controller",description="项目资料管理")
public class DocumentController {
 private final DocumentService documentService;
 private final UserService userService;
 @PostMapping("/upload")
 public BaseResponse<Long> upload(@RequestParam Long projectId,@RequestParam MultipartFile file,HttpServletRequest request) throws Exception {
  Long userId=userService.getLoginUser(request).getId();
  String name=Optional.ofNullable(file.getOriginalFilename()).orElse("");
  String type=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
  return ResultUtils.success(documentService.importDocument(projectId,name,type,file.getBytes(),userId));
 }
 @PostMapping("/text")
 public BaseResponse<Long> importText(@RequestBody DocumentTextRequest body,HttpServletRequest request) {
  return ResultUtils.success(documentService.importDocument(body.getProjectId(),body.getTitle(),"txt",
   Optional.ofNullable(body.getText()).orElse("").getBytes(StandardCharsets.UTF_8),userService.getLoginUser(request).getId()));
 }
 @GetMapping("/list")
 public BaseResponse<Page<SourceDocument>> list(@RequestParam Long projectId,@RequestParam(defaultValue="") String keyword,
 @RequestParam(defaultValue="1") int pageNum,@RequestParam(defaultValue="10") int pageSize,HttpServletRequest request) {
  return ResultUtils.success(documentService.list(projectId,keyword,pageNum,pageSize,userService.getLoginUser(request).getId()));
 }
 @GetMapping("/get")
 public BaseResponse<SourceDocument> get(@RequestParam Long id,HttpServletRequest request) {
  return ResultUtils.success(documentService.get(id,userService.getLoginUser(request).getId()));
 }
 @GetMapping("/paragraphs")
 public BaseResponse<List<SourceParagraph>> paragraphs(@RequestParam Long id,HttpServletRequest request) {
  return ResultUtils.success(documentService.paragraphs(id,userService.getLoginUser(request).getId()));
 }
 @PostMapping("/retry")
 public BaseResponse<Boolean> retry(@RequestBody DeleteRequest body,HttpServletRequest request) {
  documentService.retry(body.getId(),userService.getLoginUser(request).getId()); return ResultUtils.success(true);
 }
 @PostMapping("/delete")
 public BaseResponse<Boolean> delete(@RequestBody DeleteRequest body,HttpServletRequest request) {
  documentService.delete(body.getId(),userService.getLoginUser(request).getId()); return ResultUtils.success(true);
 }
}
