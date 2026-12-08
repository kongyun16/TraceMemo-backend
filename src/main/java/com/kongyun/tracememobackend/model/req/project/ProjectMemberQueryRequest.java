package com.kongyun.tracememobackend.model.req.project;
import com.kongyun.tracememobackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectMemberQueryRequest extends PageRequest {
 private Long projectId;
 private String keyword;
 private String projectRole;
 public long getOffset() { return (long)(getPageNum()-1)*getPageSize(); }
}
