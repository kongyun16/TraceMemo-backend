package com.kongyun.tracememobackend.ai;

import dev.langchain4j.service.*;

/** 多轮工具检索和报告写入，复用现有流式模型封装。 */
public interface ProjectInvestigationChatService {
    @SystemMessage(fromResource = "prompt/project-investigation.txt")
    TokenStream answer(@UserMessage String question);
}
