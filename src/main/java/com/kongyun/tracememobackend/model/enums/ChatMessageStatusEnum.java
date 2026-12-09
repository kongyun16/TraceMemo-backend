package com.kongyun.tracememobackend.model.enums;

/** 回答生命周期，失败和停止消息不进入后续模型上下文。 */
public enum ChatMessageStatusEnum {
    RUNNING,
    COMPLETED,
    FAILED,
    STOPPED
}
