package com.kongyun.tracememobackend.common;
import lombok.Data;
import java.util.List;
@Data
public class Page<T> {
 private long pageNumber;
 private long pageSize;
 private long totalRow;
 private long totalPage;
 private List<T> records;
 public Page(long pageNumber,long pageSize,long totalRow) {
 this.pageNumber=pageNumber; this.pageSize=pageSize; this.totalRow=totalRow;
 this.totalPage=(totalRow+pageSize-1)/pageSize;
 }
}
