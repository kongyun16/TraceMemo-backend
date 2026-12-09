package com.kongyun.tracememobackend.ai;

import com.kongyun.tracememobackend.ai.tools.ProjectInvestigationTools;
import com.kongyun.tracememobackend.ai.tools.ProjectMemoryTools;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.service.AiServices;

import lombok.RequiredArgsConstructor;

import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.util.List;

/** 只缓存业务历史，每轮重新绑定工具与模型，避免项目身份和旧工具结果串用。 */
@Component
@RequiredArgsConstructor
public class ProjectMemoryChatServiceFactory {
    private final ApplicationContext applicationContext;

    public ProjectMemoryChatService create(ProjectMemoryTools tools, List<ChatMessage> history) {
        var memory = MessageWindowChatMemory.withMaxMessages(20);
        history.forEach(memory::add);
        StreamingChatModel model =
                applicationContext.getBean("projectMemoryStreamingModel", StreamingChatModel.class);
        return AiServices.builder(ProjectMemoryChatService.class)
                .streamingChatModel(model)
                .chatMemory(memory)
                .tools(tools)
                .maxSequentialToolsInvocations(5)
                .build();
    }

    /** 调查使用独立提示词和工具预算，模型连接参数与普通问答一致。 */
    public ProjectInvestigationChatService createInvestigation(
            ProjectInvestigationTools tools, List<ChatMessage> history) {
        // 历史仍最多20条；当前轮最多30次工具调用，预留60条工具消息，避免调查问题被挤出窗口。
        var memory = MessageWindowChatMemory.withMaxMessages(100);
        history.forEach(memory::add);
        StreamingChatModel model =
                applicationContext.getBean("projectMemoryStreamingModel", StreamingChatModel.class);
        return AiServices.builder(ProjectInvestigationChatService.class)
                .streamingChatModel(model)
                .chatMemory(memory)
                .tools(tools)
                .maxSequentialToolsInvocations(15)
                .build();
    }
}
