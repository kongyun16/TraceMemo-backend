package com.kongyun.tracememobackend.ai;

import dev.langchain4j.service.*;

/** 模型自主调用只读工具，并以自然语言组织有依据的回答。 */
public interface ProjectMemoryChatService {
    @SystemMessage(fromResource = "prompt/project-memory-chat.txt")
    TokenStream answer(@UserMessage String question);
}
